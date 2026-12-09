package xyz.eaker.etlib.api.search;

import java.util.Locale;

/**
 * Pluggable search algorithm provider registered with {@link ETSearchRegistry}.
 *
 * <p>Combines two complementary capabilities:</p>
 * <ul>
 *     <li>Stateless string matching ({@link #contains}, {@link #containsIgnoreCase}, {@link #matches})
 *     for dynamic/small UI filters and low-memory search paths.</li>
 *     <li>Indexed search storage ({@link #storageBuilderFactory()}) for large datasets such as
 *     ingredient and recipe lists.</li>
 * </ul>
 */
public interface IETSearchProvider {

    /**
     * Checks whether {@code target} contains {@code query} according to this provider's matching rules.
     */
    boolean contains(String target, String query);

    /**
     * Case-insensitive variant of {@link #contains(String, String)}.
     */
    default boolean containsIgnoreCase(String target, String query) {
        return contains(target.toLowerCase(Locale.ROOT), query.toLowerCase(Locale.ROOT));
    }

    /**
     * Checks whether {@code target} matches {@code query} as a whole string.
     */
    default boolean matches(String target, String query) {
        return target.equals(query);
    }

    /**
     * Returns the factory used to build indexed search storages backed by this provider.
     */
    IETSearchStorageBuilderFactory storageBuilderFactory();

    /**
     * Convenience shortcut to create a new storage builder.
     */
    default <T> IETSearchStorageBuilder<T> createStorageBuilder() {
        return storageBuilderFactory().create();
    }

    /**
     * Convenience shortcut to create a new storage builder with a logical index identifier.
     */
    default <T> IETSearchStorageBuilder<T> createStorageBuilder(String id) {
        return storageBuilderFactory().create(id);
    }
}
