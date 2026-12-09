package xyz.eaker.etlib.search;

import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.search.IETSearchStorage;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilder;

/**
 * Builder for {@link BakedSubstringIndexSearchStorage}.
 */
public final class BakedSubstringIndexBuilder<T> implements IETSearchStorageBuilder<T> {

    private final BakedSubstringIndex.Builder<T> builder = BakedSubstringIndex.builder();
    private final @Nullable String id;

    public BakedSubstringIndexBuilder() {
        this(null);
    }

    public BakedSubstringIndexBuilder(@Nullable String id) {
        this.id = id;
    }

    @Override
    public void put(String key, T value) {
        builder.put(key, value);
    }

    @Override
    public IETSearchStorage<T> build() {
        return new BakedSubstringIndexSearchStorage<>(builder.build(), id);
    }
}
