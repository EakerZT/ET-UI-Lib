package xyz.eaker.etlib.api.search;

import java.util.Objects;

/**
 * Static facade for downstream mods ({@code jiv}, {@code et}, etc.) to perform text matching
 * and build search indexes using whichever {@link IETSearchProvider} is currently active in
 * {@link ETSearchRegistry}.
 */
public final class ETSearch {

    private static final IETSearchStorageBuilderFactory DELEGATING_BUILDER_FACTORY =
            new IETSearchStorageBuilderFactory() {
                @Override
                public <T> IETSearchStorageBuilder<T> create() {
                    return ETSearchRegistry.getActiveProvider().createStorageBuilder();
                }

                @Override
                public <T> IETSearchStorageBuilder<T> create(String id) {
                    return ETSearchRegistry.getActiveProvider().createStorageBuilder(id);
                }
            };

    private ETSearch() {}

    /**
     * Checks whether {@code target} contains {@code query} using the active search provider.
     */
    public static boolean contains(String target, String query) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(query, "query");
        return ETSearchRegistry.getActiveProvider().contains(target, query);
    }

    /**
     * Case-insensitive variant of {@link #contains(String, String)}.
     */
    public static boolean containsIgnoreCase(String target, String query) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(query, "query");
        return ETSearchRegistry.getActiveProvider().containsIgnoreCase(target, query);
    }

    /**
     * Checks whether {@code target} matches {@code query} as a whole string using the active provider.
     */
    public static boolean matches(String target, String query) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(query, "query");
        return ETSearchRegistry.getActiveProvider().matches(target, query);
    }

    /**
     * Creates a new two-phase search storage builder from the active provider.
     */
    public static <T> IETSearchStorageBuilder<T> createStorageBuilder() {
        return ETSearchRegistry.getActiveProvider().createStorageBuilder();
    }

    /**
     * Creates a new two-phase search storage builder with an optional logical index identifier.
     */
    public static <T> IETSearchStorageBuilder<T> createStorageBuilder(String id) {
        return ETSearchRegistry.getActiveProvider().createStorageBuilder(id);
    }

    /**
     * Creates a new ready-to-use empty search storage from the active provider.
     */
    public static <T> IETSearchStorage<T> createStorage() {
        return ETSearch.<T>createStorageBuilder().build();
    }

    /**
     * Creates a new ready-to-use empty search storage with an optional logical index identifier.
     */
    public static <T> IETSearchStorage<T> createStorage(String id) {
        return ETSearch.<T>createStorageBuilder(id).build();
    }

    /**
     * Returns a reusable builder factory that always delegates to the currently active provider.
     */
    public static IETSearchStorageBuilderFactory storageBuilderFactory() {
        return DELEGATING_BUILDER_FACTORY;
    }
}
