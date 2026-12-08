package xyz.eaker.etlib.manager.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import xyz.eaker.etlib.api.manager.ETManagedBlockEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Aggregates dirty {@link ETManagedBlockEntity} instances by {@code (ServerLevel, ChunkPos)} and
 * flushes them in a single merged batch per watched chunk at {@link ServerTickEvent.Post}.
 */
public final class ETChunkSyncBatcher {

    private static final Map<ServerLevel, Map<ChunkPos, Set<ETManagedBlockEntity>>> PENDING = new LinkedHashMap<>();

    private ETChunkSyncBatcher() {}

    /**
     * Registers {@code blockEntity} for end-of-tick chunk-batched delta synchronization.
     */
    public static synchronized void enqueue(ServerLevel level, ETManagedBlockEntity blockEntity) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(blockEntity, "blockEntity");
        if (blockEntity.isRemoved()) {
            return;
        }
        BlockPos pos = blockEntity.getBlockPos();
        ChunkPos chunkPos = new ChunkPos(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())
        );
        PENDING.computeIfAbsent(level, ignored -> new LinkedHashMap<>())
                .computeIfAbsent(chunkPos, ignored -> new LinkedHashSet<>())
                .add(blockEntity);
    }

    public static synchronized int pendingChunkCount(ServerLevel level) {
        Map<ChunkPos, Set<ETManagedBlockEntity>> chunks = PENDING.get(level);
        return chunks != null ? chunks.size() : 0;
    }

    public static synchronized void clearAll() {
        PENDING.clear();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            synchronized (ETChunkSyncBatcher.class) {
                PENDING.remove(serverLevel);
            }
        }
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        flushAll();
    }

    /**
     * Drains all pending dirty block entities across all levels:
     * <ul>
     *   <li>Chunks with no real tracking players (excluding {@link FakePlayer}) have their dirty
     *       flags cleared directly with zero serialization and zero packet allocation.</li>
     *   <li>Watched chunks merge all dirty BE deltas into {@link ChunkSyncBatchS2CPayload} packets
     *       (automatically split at {@link ChunkSyncBatchS2CPayload#MAX_BATCH_BYTES}).</li>
     * </ul>
     */
    public static void flushAll() {
        Map<ServerLevel, Map<ChunkPos, Set<ETManagedBlockEntity>>> snapshot;
        synchronized (ETChunkSyncBatcher.class) {
            if (PENDING.isEmpty()) {
                return;
            }
            snapshot = new LinkedHashMap<>(PENDING);
            PENDING.clear();
        }

        for (Map.Entry<ServerLevel, Map<ChunkPos, Set<ETManagedBlockEntity>>> levelEntry : snapshot.entrySet()) {
            ServerLevel level = levelEntry.getKey();
            for (Map.Entry<ChunkPos, Set<ETManagedBlockEntity>> chunkEntry : levelEntry.getValue().entrySet()) {
                ChunkPos chunkPos = chunkEntry.getKey();
                Set<ETManagedBlockEntity> dirtyBes = chunkEntry.getValue();
                if (dirtyBes.isEmpty()) {
                    continue;
                }

                List<ServerPlayer> watchers = findRealWatchers(level, chunkPos);
                if (watchers.isEmpty()) {
                    // Nobody watching this chunk -> clear dirty bits with zero serialization overhead
                    for (ETManagedBlockEntity be : dirtyBes) {
                        be.getManagedHolder().clearDirtySyncFields();
                    }
                    continue;
                }

                List<ChunkSyncBatchS2CPayload.Entry> entries = new ArrayList<>(dirtyBes.size());
                for (ETManagedBlockEntity be : dirtyBes) {
                    if (be.isRemoved() || be.getLevel() != level) {
                        be.getManagedHolder().clearDirtySyncFields();
                        continue;
                    }
                    byte[] bytes = be.getManagedHolder().writeDirtySyncBytes(level.registryAccess());
                    if (bytes.length > 0) {
                        entries.add(new ChunkSyncBatchS2CPayload.Entry(be.getBlockPos(), bytes));
                    }
                }

                if (entries.isEmpty()) {
                    continue;
                }

                List<ChunkSyncBatchS2CPayload> batches = ChunkSyncBatchS2CPayload.splitIntoBatches(
                        chunkPos, entries, ChunkSyncBatchS2CPayload.MAX_BATCH_BYTES);
                for (ServerPlayer watcher : watchers) {
                    for (ChunkSyncBatchS2CPayload batch : batches) {
                        PacketDistributor.sendToPlayer(watcher, batch);
                    }
                }
            }
        }
    }

    private static List<ServerPlayer> findRealWatchers(ServerLevel level, ChunkPos chunkPos) {
        List<ServerPlayer> raw = level.getChunkSource().chunkMap.getPlayers(chunkPos, false);
        if (raw.isEmpty()) {
            return List.of();
        }
        List<ServerPlayer> realPlayers = new ArrayList<>(raw.size());
        for (ServerPlayer player : raw) {
            if (!(player instanceof FakePlayer) && !player.isFakePlayer()) {
                realPlayers.add(player);
            }
        }
        return realPlayers;
    }
}
