package xyz.eaker.etlib.search;

import xyz.eaker.etlib.api.search.IETSearchProvider;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilder;
import xyz.eaker.etlib.api.search.IETSearchStorageBuilderFactory;

/**
 * Built-in default {@link IETSearchProvider} using plain substring matching and
 * {@link BakedSubstringIndex}.
 */
public final class ETDefaultSearchProvider implements IETSearchProvider {

    public static final ETDefaultSearchProvider INSTANCE = new ETDefaultSearchProvider();

    private static final IETSearchStorageBuilderFactory BUILDER_FACTORY = new IETSearchStorageBuilderFactory() {
        @Override
        public <T> IETSearchStorageBuilder<T> create() {
            return new BakedSubstringIndexBuilder<>();
        }

        @Override
        public <T> IETSearchStorageBuilder<T> create(String id) {
            return new BakedSubstringIndexBuilder<>(id);
        }
    };

    private ETDefaultSearchProvider() {}

    @Override
    public boolean contains(String target, String query) {
        return target.contains(query);
    }

    @Override
    public IETSearchStorageBuilderFactory storageBuilderFactory() {
        return BUILDER_FACTORY;
    }
}
