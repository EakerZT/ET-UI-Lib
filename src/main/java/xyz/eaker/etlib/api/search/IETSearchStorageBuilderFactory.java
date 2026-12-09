package xyz.eaker.etlib.api.search;

import java.util.Objects;

/**
 * Creates {@link IETSearchStorageBuilder} instances for independent search indexes.
 */
@FunctionalInterface
public interface IETSearchStorageBuilderFactory {

    /**
     * Creates a new empty search storage builder.
     */
    <T> IETSearchStorageBuilder<T> create();

    /**
     * Creates a new empty search storage builder with an optional stable logical identifier
     * (e.g. {@code "unprefixed"}, {@code "tooltips"}, {@code "tags"}).
     *
     * <p>The identifier is purely diagnostic/hint metadata; callers still supply all indexed keys
     * and values via {@link IETSearchStorageBuilder#put(String, Object)}.</p>
     */
    default <T> IETSearchStorageBuilder<T> create(String id) {
        Objects.requireNonNull(id, "id");
        return create();
    }

    /**
     * Adapts a live {@link IETSearchStorageFactory} into a builder factory whose {@code build()}
     * returns the populated storage directly.
     */
    static IETSearchStorageBuilderFactory fromStorageFactory(IETSearchStorageFactory factory) {
        Objects.requireNonNull(factory, "factory");
        return new IETSearchStorageBuilderFactory() {
            @Override
            public <T> IETSearchStorageBuilder<T> create() {
                return wrap(factory.createSearchStorage());
            }

            @Override
            public <T> IETSearchStorageBuilder<T> create(String id) {
                return wrap(factory.createSearchStorage(id));
            }

            private <T> IETSearchStorageBuilder<T> wrap(IETSearchStorage<T> storage) {
                return new IETSearchStorageBuilder<>() {
                    @Override
                    public void put(String key, T value) {
                        storage.put(key, value);
                    }

                    @Override
                    public IETSearchStorage<T> build() {
                        return storage;
                    }
                };
            }
        };
    }
}
