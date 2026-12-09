package xyz.eaker.etlib.search;

import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.search.IETSearchStorage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Default {@link IETSearchStorage} backed by an immutable {@link BakedSubstringIndex} for initial
 * bulk data, plus a lazy runtime overflow list for entries added after {@code build()}.
 */
public final class BakedSubstringIndexSearchStorage<T> implements IETSearchStorage<T> {

    private record Entry<T>(String key, T value) {}

    private final BakedSubstringIndex<T> bakedStorage;
    private final @Nullable String id;
    private final Object runtimeLock = new Object();
    private volatile @Nullable List<Entry<T>> runtimeEntries;

    public BakedSubstringIndexSearchStorage(BakedSubstringIndex<T> bakedStorage, @Nullable String id) {
        this.bakedStorage = Objects.requireNonNull(bakedStorage, "bakedStorage");
        this.id = id;
    }

    @Override
    public void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer) {
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(resultsConsumer, "resultsConsumer");
        if (token.isEmpty()) {
            return;
        }
        bakedStorage.getSearchResults(token, resultsConsumer);

        List<Entry<T>> extra = runtimeEntries;
        if (extra != null) {
            Set<T> matches = Collections.newSetFromMap(new IdentityHashMap<>());
            synchronized (runtimeLock) {
                for (Entry<T> entry : extra) {
                    if (entry.key().contains(token)) {
                        matches.add(entry.value());
                    }
                }
            }
            if (!matches.isEmpty()) {
                resultsConsumer.accept(matches);
            }
        }
    }

    @Override
    public void getAllElements(Consumer<Collection<T>> resultsConsumer) {
        Objects.requireNonNull(resultsConsumer, "resultsConsumer");
        Collection<T> baked = bakedStorage.getAllElements();
        if (!baked.isEmpty()) {
            resultsConsumer.accept(baked);
        }

        List<Entry<T>> extra = runtimeEntries;
        if (extra != null) {
            Set<T> extraValues = Collections.newSetFromMap(new IdentityHashMap<>());
            synchronized (runtimeLock) {
                for (Entry<T> entry : extra) {
                    extraValues.add(entry.value());
                }
            }
            if (!extraValues.isEmpty()) {
                resultsConsumer.accept(extraValues);
            }
        }
    }

    @Override
    public void put(String key, T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        synchronized (runtimeLock) {
            List<Entry<T>> extra = runtimeEntries;
            if (extra == null) {
                extra = new ArrayList<>();
                runtimeEntries = extra;
            }
            extra.add(new Entry<>(key, value));
        }
    }

    @Override
    public String statistics() {
        int runtimeCount = 0;
        List<Entry<T>> extra = runtimeEntries;
        if (extra != null) {
            synchronized (runtimeLock) {
                runtimeCount = extra.size();
            }
        }
        String prefix = id != null ? "BakedSubstringIndexSearchStorage[" + id + "]" : "BakedSubstringIndexSearchStorage";
        return prefix + "{baked=" + bakedStorage + ", runtimeEntries=" + runtimeCount + "}";
    }
}
