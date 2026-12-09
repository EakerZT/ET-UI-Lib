package xyz.eaker.etlib.api.search;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * Storage backend for indexed text search.
 *
 * <p>Implementations index {@code (key, value)} pairs and return matching values for single search
 * tokens. Upper layers (such as item viewers or UI filters) handle query tokenization, prefixes,
 * and boolean operators, while the storage focuses solely on matching a single token.</p>
 *
 * @param <T> the type of values stored in the search index
 */
public interface IETSearchStorage<T> {

    /**
     * Searches for values whose indexed key matches {@code token}.
     *
     * @param token           the search token
     * @param resultsConsumer receives one or more collections of matching values
     */
    void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer);

    /**
     * Supplies all values stored in this search index.
     *
     * @param resultsConsumer receives one or more collections containing all stored values
     */
    void getAllElements(Consumer<Collection<T>> resultsConsumer);

    /**
     * Adds a value to the search index at runtime.
     *
     * @param key   the searchable string key
     * @param value the value to associate with {@code key}
     */
    void put(String key, T value);

    /**
     * Returns implementation-specific statistics for diagnostics and logging.
     */
    default String statistics() {
        return getClass().getSimpleName();
    }
}
