package xyz.eaker.etlib.api.search;

/**
 * Two-phase builder for an {@link IETSearchStorage}.
 *
 * <p>Callers populate initial entries via {@link #put(String, Object)} and then call {@link #build()}
 * to finalize the index. This allows implementations (such as baked q-gram or suffix indexes) to
 * preprocess and compact the initial dataset before queries begin.</p>
 *
 * <p>The built {@link IETSearchStorage} must still accept runtime additions via
 * {@link IETSearchStorage#put(String, Object)}.</p>
 *
 * @param <T> the type of values stored in the search index
 */
public interface IETSearchStorageBuilder<T> {

    /**
     * Adds an entry to the initial search index.
     *
     * @param key   the searchable string key
     * @param value the value to associate with {@code key}
     */
    void put(String key, T value);

    /**
     * Finalizes the initial dataset and returns the searchable storage.
     */
    IETSearchStorage<T> build();
}
