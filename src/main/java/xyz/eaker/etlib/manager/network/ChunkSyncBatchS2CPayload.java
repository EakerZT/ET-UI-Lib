package xyz.eaker.etlib.manager.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import xyz.eaker.etlib.api.manager.ETManagedBlockEntity;
import xyz.eaker.etlib.neoforge.ETLibMod;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * S2C chunk-batched AutoManage delta payload carrying {@code (BlockPos, byte[])} entries for
 * dirty {@link ETManagedBlockEntity} instances within a single chunk {@code (chunkX, chunkZ)}.
 */
public record ChunkSyncBatchS2CPayload(int chunkX, int chunkZ, List<Entry> entries) implements CustomPacketPayload {

    /**
     * Default per-packet byte ceiling (256 KB) before automatic batch splitting.
     */
    public static final int MAX_BATCH_BYTES = 256 * 1024;

    private static final int PACKET_HEADER_OVERHEAD_BYTES = 12;
    private static final int ENTRY_OVERHEAD_BYTES = 13;

    public record Entry(BlockPos pos, byte[] data) {
        public Entry {
            Objects.requireNonNull(pos, "pos");
            Objects.requireNonNull(data, "data");
        }

        public int estimatedWireBytes() {
            return ENTRY_OVERHEAD_BYTES + data.length;
        }
    }

    public static final Type<ChunkSyncBatchS2CPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(ETLibMod.MOD_ID, "chunk_sync_batch_s2c"));

    public static final StreamCodec<FriendlyByteBuf, ChunkSyncBatchS2CPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ChunkSyncBatchS2CPayload decode(FriendlyByteBuf buf) {
            int chunkX = buf.readVarInt();
            int chunkZ = buf.readVarInt();
            int count = buf.readVarInt();
            List<Entry> entries = new ArrayList<>(Math.max(0, count));
            for (int i = 0; i < count; i++) {
                BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
                byte[] data = buf.readByteArray();
                entries.add(new Entry(pos, data));
            }
            return new ChunkSyncBatchS2CPayload(chunkX, chunkZ, entries);
        }

        @Override
        public void encode(FriendlyByteBuf buf, ChunkSyncBatchS2CPayload payload) {
            buf.writeVarInt(payload.chunkX());
            buf.writeVarInt(payload.chunkZ());
            List<Entry> entries = payload.entries();
            buf.writeVarInt(entries.size());
            for (Entry entry : entries) {
                BlockPos.STREAM_CODEC.encode(buf, entry.pos());
                buf.writeByteArray(entry.data());
            }
        }
    };

    public ChunkSyncBatchS2CPayload {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    public ChunkSyncBatchS2CPayload(ChunkPos chunkPos, List<Entry> entries) {
        this(Objects.requireNonNull(chunkPos, "chunkPos").x(), chunkPos.z(), entries);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static List<ChunkSyncBatchS2CPayload> splitIntoBatches(
            ChunkPos chunkPos,
            List<Entry> entries,
            int maxBatchBytes
    ) {
        Objects.requireNonNull(chunkPos, "chunkPos");
        return splitIntoBatches(chunkPos.x(), chunkPos.z(), entries, maxBatchBytes);
    }

    /**
     * Splits {@code entries} for chunk {@code (chunkX, chunkZ)} into one or more
     * {@link ChunkSyncBatchS2CPayload} packets, ensuring each packet stays within
     * {@code maxBatchBytes} (unless a single entry alone exceeds {@code maxBatchBytes}, in which
     * case it is placed in its own single-entry packet).
     */
    public static List<ChunkSyncBatchS2CPayload> splitIntoBatches(
            int chunkX,
            int chunkZ,
            List<Entry> entries,
            int maxBatchBytes
    ) {
        Objects.requireNonNull(entries, "entries");
        if (maxBatchBytes <= 0) {
            throw new IllegalArgumentException("maxBatchBytes must be > 0");
        }
        if (entries.isEmpty()) {
            return List.of();
        }

        List<ChunkSyncBatchS2CPayload> batches = new ArrayList<>();
        List<Entry> current = new ArrayList<>();
        int currentBytes = PACKET_HEADER_OVERHEAD_BYTES;

        for (Entry entry : entries) {
            int entryBytes = entry.estimatedWireBytes();
            if (!current.isEmpty() && currentBytes + entryBytes > maxBatchBytes) {
                batches.add(new ChunkSyncBatchS2CPayload(chunkX, chunkZ, current));
                current = new ArrayList<>();
                currentBytes = PACKET_HEADER_OVERHEAD_BYTES;
            }
            current.add(entry);
            currentBytes += entryBytes;
        }

        if (!current.isEmpty()) {
            batches.add(new ChunkSyncBatchS2CPayload(chunkX, chunkZ, current));
        }
        return batches;
    }

    public static void handleClient(ChunkSyncBatchS2CPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player == null) {
                return;
            }
            Level level = player.level();
            if (level == null || !level.isClientSide()) {
                return;
            }
            if (!level.hasChunk(payload.chunkX(), payload.chunkZ())) {
                return;
            }
            for (Entry entry : payload.entries()) {
                BlockEntity be = level.getBlockEntity(entry.pos());
                if (be instanceof ETManagedBlockEntity managedBe && !managedBe.isRemoved()) {
                    managedBe.getManagedHolder().readSyncBytes(entry.data(), level.registryAccess());
                }
            }
        });
    }
}
