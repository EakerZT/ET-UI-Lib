/* ETLib relocation: moved package to xyz.eaker.etlib.search; search behavior is unchanged. */
/* Copyright (c) 2026 James Mitchell. MIT License. */
package xyz.eaker.etlib.search;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jspecify.annotations.Nullable;

import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Immutable q-gram substring index for data that is built once and queried many times.
 *
 * <p>Stores each key by its unique 1- to 3-character UTF-16 fragments. Queries of length 1..3 use
 * an exact fragment lookup; longer queries intersect unique 3-character query fragments (shortest
 * posting list first) and verify candidates with {@link String#contains(CharSequence)}.</p>
 *
 * <p>Values are deduplicated by identity ({@link IdentityHashMap}).</p>
 *
 * @param <T> the value type stored in the index
 */
public final class BakedSubstringIndex<T> {
    private static final int[] NO_ENTRIES = new int[0];

    private final String[] keys;
    private final Object[] values;
    private final Long2ObjectOpenHashMap<int[]> entriesByGram;
    private final boolean deduplicateResults;

    private BakedSubstringIndex(
            String[] keys,
            Object[] values,
            Long2ObjectOpenHashMap<int[]> entriesByGram,
            boolean deduplicateResults
    ) {
        this.keys = keys;
        this.values = values;
        this.entriesByGram = entriesByGram;
        this.deduplicateResults = deduplicateResults;
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
    }

    public int entryCount() {
        return keys.length;
    }

    public int gramCount() {
        return entriesByGram.size();
    }

    public void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer) {
        Objects.requireNonNull(resultsConsumer, "resultsConsumer");
        Collection<T> results = getSearchResults(token);
        if (!results.isEmpty()) {
            resultsConsumer.accept(results);
        }
    }

    public Collection<T> getSearchResults(String token) {
        Objects.requireNonNull(token, "token");
        if (token.isEmpty()) {
            return Collections.emptyList();
        }

        int[] candidateEntries = candidateEntries(token);
        if (candidateEntries == null || candidateEntries.length == 0) {
            return Collections.emptyList();
        }

        boolean verifyCandidates = token.length() > 3;
        if (deduplicateResults) {
            return deduplicatedResults(token, candidateEntries, verifyCandidates);
        }

        CandidateResultCollection results = new CandidateResultCollection(token, candidateEntries, verifyCandidates);
        if (results.isEmpty()) {
            return Collections.emptyList();
        }
        return results;
    }

    public Collection<T> getAllElements() {
        if (values.length == 0) {
            return Collections.emptyList();
        }
        if (!deduplicateResults) {
            List<T> results = new ArrayList<>(values.length);
            for (Object value : values) {
                results.add(value(value));
            }
            return Collections.unmodifiableList(results);
        }

        Set<T> results = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object value : values) {
            results.add(value(value));
        }
        return Collections.unmodifiableSet(results);
    }

    private Collection<T> deduplicatedResults(String token, int[] candidateEntries, boolean verifyCandidates) {
        Set<T> results = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int entryIndex : candidateEntries) {
            if (!verifyCandidates || keys[entryIndex].contains(token)) {
                results.add(valueAt(entryIndex));
            }
        }
        if (results.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableSet(results);
    }

    private int @Nullable [] candidateEntries(String token) {
        int tokenLength = token.length();
        if (tokenLength <= 3) {
            return entriesByGram.get(encodeGram(token, 0, tokenLength));
        }

        int maxGramCount = tokenLength - 2;
        long[] grams = new long[maxGramCount];
        int[][] postings = new int[maxGramCount][];
        int gramCount = 0;
        for (int i = 0; i <= tokenLength - 3; i++) {
            long gram = encodeGram(token, i, 3);
            if (contains(grams, gramCount, gram)) {
                continue;
            }

            int[] entries = entriesByGram.get(gram);
            if (entries == null) {
                return null;
            }
            int insertAt = gramCount;
            while (insertAt > 0 && postings[insertAt - 1].length > entries.length) {
                grams[insertAt] = grams[insertAt - 1];
                postings[insertAt] = postings[insertAt - 1];
                insertAt--;
            }
            grams[insertAt] = gram;
            postings[insertAt] = entries;
            gramCount++;
        }
        if (gramCount == 0) {
            return NO_ENTRIES;
        }
        if (gramCount == 1) {
            return postings[0];
        }

        return intersectPostings(postings, gramCount);
    }

    private T valueAt(int index) {
        return value(values[index]);
    }

    @SuppressWarnings("unchecked")
    private static <T> T value(Object value) {
        return (T) value;
    }

    @Override
    public String toString() {
        return "BakedSubstringIndex{entries=" + keys.length + ", grams=" + entriesByGram.size() + "}";
    }

    private final class CandidateResultCollection extends AbstractCollection<T> {
        private final String token;
        private final int[] candidateEntries;
        private final boolean verifyCandidates;
        private volatile int size = -1;

        private CandidateResultCollection(String token, int[] candidateEntries, boolean verifyCandidates) {
            this.token = token;
            this.candidateEntries = candidateEntries;
            this.verifyCandidates = verifyCandidates;
        }

        @Override
        public Iterator<T> iterator() {
            return new Iterator<>() {
                private int nextCandidateIndex = findNextCandidate(0);

                @Override
                public boolean hasNext() {
                    return nextCandidateIndex >= 0;
                }

                @Override
                public T next() {
                    if (nextCandidateIndex < 0) {
                        throw new NoSuchElementException();
                    }
                    int entryIndex = candidateEntries[nextCandidateIndex];
                    nextCandidateIndex = findNextCandidate(nextCandidateIndex + 1);
                    return valueAt(entryIndex);
                }
            };
        }

        @Override
        public int size() {
            if (size < 0) {
                int count = 0;
                for (int entryIndex : candidateEntries) {
                    if (matches(entryIndex)) {
                        count++;
                    }
                }
                size = count;
            }
            return size;
        }

        private int findNextCandidate(int startIndex) {
            for (int i = startIndex; i < candidateEntries.length; i++) {
                if (matches(candidateEntries[i])) {
                    return i;
                }
            }
            return -1;
        }

        private boolean matches(int entryIndex) {
            return !verifyCandidates || keys[entryIndex].contains(token);
        }
    }

    public static final class Builder<T> {
        private final List<String> keys = new ArrayList<>();
        private final List<T> values = new ArrayList<>();

        private Builder() {}

        public Builder<T> put(String key, T value) {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
            keys.add(key);
            values.add(value);
            return this;
        }

        public BakedSubstringIndex<T> build() {
            String[] keyArray = keys.toArray(String[]::new);
            Object[] valueArray = values.toArray();
            Long2ObjectOpenHashMap<IntArrayList> mutableEntriesByGram = new Long2ObjectOpenHashMap<>();
            Long2IntOpenHashMap lastEntryByGram = new Long2IntOpenHashMap();
            lastEntryByGram.defaultReturnValue(-1);
            Set<T> seenValues = Collections.newSetFromMap(new IdentityHashMap<>());
            boolean deduplicateResults = false;

            for (int entryIndex = 0; entryIndex < keyArray.length; entryIndex++) {
                String key = keyArray[entryIndex];
                addGrams(mutableEntriesByGram, lastEntryByGram, key, entryIndex);
                if (!seenValues.add(values.get(entryIndex))) {
                    deduplicateResults = true;
                }
            }

            Long2ObjectOpenHashMap<int[]> entriesByGram = new Long2ObjectOpenHashMap<>(mutableEntriesByGram.size());
            for (Long2ObjectMap.Entry<IntArrayList> entry : mutableEntriesByGram.long2ObjectEntrySet()) {
                entriesByGram.put(entry.getLongKey(), entry.getValue().toIntArray());
            }
            return new BakedSubstringIndex<>(keyArray, valueArray, entriesByGram, deduplicateResults);
        }

        private static void addGrams(
                Long2ObjectOpenHashMap<IntArrayList> entriesByGram,
                Long2IntOpenHashMap lastEntryByGram,
                String key,
                int entryIndex
        ) {
            int keyLength = key.length();
            for (int gramLength = 1; gramLength <= 3 && gramLength <= keyLength; gramLength++) {
                for (int i = 0; i <= keyLength - gramLength; i++) {
                    long gram = encodeGram(key, i, gramLength);
                    if (lastEntryByGram.get(gram) == entryIndex) {
                        continue;
                    }
                    IntArrayList entries = entriesByGram.get(gram);
                    if (entries == null) {
                        entries = new IntArrayList();
                        entriesByGram.put(gram, entries);
                    }
                    entries.add(entryIndex);
                    lastEntryByGram.put(gram, entryIndex);
                }
            }
        }
    }

    private static long encodeGram(String string, int offset, int length) {
        long gram = (long) length << 48;
        for (int i = 0; i < length; i++) {
            gram |= (long) string.charAt(offset + i) << ((2 - i) * 16);
        }
        return gram;
    }

    private static boolean contains(long[] values, int length, long value) {
        for (int i = 0; i < length; i++) {
            if (values[i] == value) {
                return true;
            }
        }
        return false;
    }

    private static int[] intersectPostings(int[][] postings, int postingCount) {
        int[] current = postings[0];
        int currentLength = current.length;
        for (int i = 1; i < postingCount; i++) {
            int[] next = postings[i];
            int[] output = new int[Math.min(currentLength, next.length)];
            currentLength = intersect(current, currentLength, next, output);
            if (currentLength == 0) {
                return NO_ENTRIES;
            }
            current = output;
        }
        if (currentLength == current.length) {
            return current;
        }

        int[] output = new int[currentLength];
        System.arraycopy(current, 0, output, 0, currentLength);
        return output;
    }

    private static int intersect(int[] left, int leftLength, int[] right, int[] output) {
        int leftIndex = 0;
        int rightIndex = 0;
        int outputIndex = 0;
        while (leftIndex < leftLength && rightIndex < right.length) {
            int leftValue = left[leftIndex];
            int rightValue = right[rightIndex];
            if (leftValue == rightValue) {
                output[outputIndex++] = leftValue;
                leftIndex++;
                rightIndex++;
            } else if (leftValue < rightValue) {
                leftIndex++;
            } else {
                rightIndex++;
            }
        }
        return outputIndex;
    }
}
