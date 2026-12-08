package xyz.eaker.etlib.api.manager;

/**
 * Incremental server-to-client sync delivery strategy for {@link ETManagedBlockEntity}.
 */
public enum ETSyncMode {
    /**
     * Aggregates dirty block entities per {@code (ServerLevel, ChunkPos)} and flushes once at
     * {@code ServerTickEvent.Post}. Skips serialization entirely when no real player is tracking
     * the chunk, and splits oversized chunk batches above 256 KB automatically. (Default)
     */
    CHUNK_BATCH,

    /**
     * Dispatches updates immediately via vanilla {@code Level#sendBlockUpdated} and
     * {@code ClientboundBlockEntityDataPacket}.
     */
    DIRECT
}
