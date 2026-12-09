package xyz.eaker.etlib.api.search;

import java.util.Objects;

/**
 * Creates live {@link IETSearchStorage} instances for implementations that do not need a separate
 * build/bake phase.
 */
@FunctionalInterface
public interface IETSearchStorageFactory {

    /**
     * Creates a new empty search storage.
     */
    <T> IETSearchStorage<T> createSearchStorage();

    /**
     * Creates a new empty search storage with an optional logical index identifier
     * (e.g. {@code "unprefixed"}, {@code "tooltips"}, {@code "tags"}).
     */
    default <T> IETSearchStorage<T> createSearchStorage(String id) {
        Objects.requireNonNull(id, "id");
        return createSearchStorage();
    }

    /**
     * Adapts this factory into an {@link IETSearchStorageBuilderFactory}.
     */
    default IETSearchStorageBuilderFactory asBuilderFactory() {
        return IETSearchStorageBuilderFactory.fromStorageFactory(this);
    }
}
