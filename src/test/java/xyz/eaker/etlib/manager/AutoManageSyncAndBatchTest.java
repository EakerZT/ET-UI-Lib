package xyz.eaker.etlib.manager;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.api.manager.ETManagedHolder;
import xyz.eaker.etlib.api.manager.IETManaged;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.manager.annotation.AutoRerender;
import xyz.eaker.etlib.api.manager.annotation.AutoSync;
import xyz.eaker.etlib.api.manager.annotation.OnClientFieldChange;
import xyz.eaker.etlib.manager.network.ChunkSyncBatchS2CPayload;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AutoManageSyncAndBatchTest {

    static class ChildHeater implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        private final @Nullable IETManaged parent;

        @AutoSync
        int temperature = 20;

        @AutoSync
        @AutoRerender
        boolean glowing = false;

        int tempCallbackCount = 0;
        int lastOldTemp = -1;
        int lastNewTemp = -1;

        ChildHeater(@Nullable IETManaged parent) {
            this.parent = parent;
        }

        @OnClientFieldChange("temperature")
        private void onTempChange(int oldVal, int newVal) {
            tempCallbackCount++;
            lastOldTemp = oldVal;
            lastNewTemp = newVal;
        }

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }

        @Override
        public @Nullable IETManaged getParentSyncObject() {
            return parent;
        }
    }

    static class SyncableMachine implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist
        int secretPersistOnly = 42;

        @AutoSync
        int progress = 0;

        @AutoSync
        @AutoRerender
        @Nullable String activeCamo = "stone";

        @AutoSync
        final List<String> logs = new ArrayList<>(List.of("boot"));

        @AutoSync
        final ChildHeater heater = new ChildHeater(this);

        int syncRequestCount = 0;
        int rerenderCount = 0;

        int progressZeroArgCalls = 0;
        int camoChangeCalls = 0;
        @Nullable String observedOldCamo = "unset";
        @Nullable String observedNewCamo = "unset";

        List<String> observedOldLogs = List.of();
        List<String> observedNewLogs = List.of();
        int logsCallbackCalls = 0;

        int multiListenerCalls = 0;

        @OnClientFieldChange("progress")
        private void onProgressChanged() {
            progressZeroArgCalls++;
        }

        @OnClientFieldChange("activeCamo")
        private void onCamoChanged(@Nullable String oldVal, @Nullable String newVal) {
            camoChangeCalls++;
            observedOldCamo = oldVal;
            observedNewCamo = newVal;
        }

        @OnClientFieldChange("logs")
        private void onLogsChanged(List<String> oldVal, List<String> newVal) {
            logsCallbackCalls++;
            observedOldLogs = oldVal;
            observedNewLogs = List.copyOf(newVal);
        }

        @OnClientFieldChange({"progress", "activeCamo"})
        private void onEitherChanged() {
            multiListenerCalls++;
        }

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }

        @Override
        public void onManagedSyncRequested() {
            syncRequestCount++;
        }

        @Override
        public void scheduleRenderUpdate() {
            rerenderCount++;
        }
    }

    @Test
    void manualDirtyDeltaSyncOnlySendsMarkedFieldsAndValidatesFieldNames() {
        SyncableMachine server = new SyncableMachine();
        SyncableMachine client = new SyncableMachine();

        // Unknown or non-@AutoSync field names fail immediately
        assertThrows(IllegalArgumentException.class, () -> server.markSyncDirty("nonExistent"));
        assertThrows(IllegalArgumentException.class, () -> server.markSyncDirty("secretPersistOnly"));

        // Mutate both progress and activeCamo, but ONLY mark progress dirty
        server.progress = 75;
        server.activeCamo = "obsidian";
        server.markSyncDirty("progress");

        assertEquals(1, server.syncRequestCount);
        assertTrue(server.getManagedHolder().isFieldSyncDirty("progress"));
        assertFalse(server.getManagedHolder().isFieldSyncDirty("activeCamo"));

        byte[] delta = server.getManagedHolder().writeDirtySyncBytes(RegistryAccess.EMPTY);
        assertFalse(server.getManagedHolder().hasDirtySyncFields());

        client.getManagedHolder().readSyncBytes(delta, RegistryAccess.EMPTY);
        assertEquals(75, client.progress);
        assertEquals("stone", client.activeCamo); // Unmarked field was NOT sent!
        assertEquals(1, client.progressZeroArgCalls);
        assertEquals(1, client.multiListenerCalls);
        assertEquals(0, client.rerenderCount); // progress does not have @AutoRerender

        // Re-sending identical value should NOT fire callbacks or rerender
        server.markSyncDirty("progress");
        byte[] sameDelta = server.getManagedHolder().writeDirtySyncBytes(RegistryAccess.EMPTY);
        client.getManagedHolder().readSyncBytes(sameDelta, RegistryAccess.EMPTY);
        assertEquals(1, client.progressZeroArgCalls);
    }

    @Test
    void supportsNonNullToNullSyncRerenderAndInPlaceCollectionOldNewSnapshot() {
        SyncableMachine server = new SyncableMachine();
        SyncableMachine client = new SyncableMachine();

        // Transition activeCamo from "stone" -> null, and mutate final List in place
        server.activeCamo = null;
        server.logs.clear();
        server.logs.addAll(List.of("step1", "step2"));
        server.markSyncDirty("activeCamo", "logs");

        byte[] delta = server.getManagedHolder().writeDirtySyncBytes(RegistryAccess.EMPTY);
        client.getManagedHolder().readSyncBytes(delta, RegistryAccess.EMPTY);

        assertNull(client.activeCamo);
        assertEquals(1, client.camoChangeCalls);
        assertEquals("stone", client.observedOldCamo);
        assertNull(client.observedNewCamo);
        assertEquals(1, client.rerenderCount); // @AutoRerender triggered on transition to null!

        // Verify 2-arg @OnClientFieldChange received pre-mutation snapshot ["boot"] and new ["step1", "step2"]
        assertEquals(1, client.logsCallbackCalls);
        assertEquals(List.of("boot"), client.observedOldLogs);
        assertEquals(List.of("step1", "step2"), client.observedNewLogs);

        // Transition activeCamo back from null -> "diamond_block"
        server.activeCamo = "diamond_block";
        server.markSyncDirty("activeCamo");
        client.getManagedHolder().readSyncBytes(
                server.getManagedHolder().writeDirtySyncBytes(RegistryAccess.EMPTY),
                RegistryAccess.EMPTY
        );
        assertEquals("diamond_block", client.activeCamo);
        assertEquals(2, client.camoChangeCalls);
        assertNull(client.observedOldCamo);
        assertEquals("diamond_block", client.observedNewCamo);
        assertEquals(2, client.rerenderCount);
    }

    @Test
    void nestedManagedChildBubblesDirtyAndPropagatesCallbacksAndRerender() {
        SyncableMachine server = new SyncableMachine();
        SyncableMachine client = new SyncableMachine();

        // Mark dirty directly on nested child component
        server.heater.temperature = 850;
        server.heater.glowing = true;
        server.heater.markSyncDirty("temperature", "glowing");

        // Parent automatically marked its "heater" field dirty and received onManagedSyncRequested()
        assertTrue(server.getManagedHolder().isFieldSyncDirty("heater"));
        assertTrue(server.syncRequestCount > 0);

        byte[] delta = server.getManagedHolder().writeDirtySyncBytes(RegistryAccess.EMPTY);
        client.getManagedHolder().readSyncBytes(delta, RegistryAccess.EMPTY);

        assertEquals(850, client.heater.temperature);
        assertTrue(client.heater.glowing);
        assertEquals(1, client.heater.tempCallbackCount);
        assertEquals(20, client.heater.lastOldTemp);
        assertEquals(850, client.heater.lastNewTemp);
        // Child's @AutoRerender on glowing propagated to parent's scheduleRenderUpdate()!
        assertEquals(1, client.rerenderCount);
    }

    @Test
    void fullSyncRoundtripsAllSyncFieldsOnInitialLoad() {
        SyncableMachine server = new SyncableMachine();
        server.progress = 99;
        server.activeCamo = "copper";
        server.heater.temperature = 500;

        SyncableMachine freshClient = new SyncableMachine();
        byte[] full = server.getManagedHolder().writeFullSyncBytes(RegistryAccess.EMPTY);
        freshClient.getManagedHolder().readSyncBytes(full, RegistryAccess.EMPTY);

        assertEquals(99, freshClient.progress);
        assertEquals("copper", freshClient.activeCamo);
        assertEquals(500, freshClient.heater.temperature);
        assertEquals(1, freshClient.progressZeroArgCalls);
        assertEquals(1, freshClient.camoChangeCalls);
        assertEquals(1, freshClient.rerenderCount);
    }

    @Test
    void chunkSyncBatchPayloadEncodesAndSplitsOversizedBatches() {
        int chunkX = 3;
        int chunkZ = -7;
        List<ChunkSyncBatchS2CPayload.Entry> entries = List.of(
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(48, 64, -112), new byte[120]),
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(49, 64, -112), new byte[120]),
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(50, 64, -112), new byte[120])
        );

        // 1. All fit in default 256 KB ceiling
        List<ChunkSyncBatchS2CPayload> single = ChunkSyncBatchS2CPayload.splitIntoBatches(
                chunkX, chunkZ, entries, ChunkSyncBatchS2CPayload.MAX_BATCH_BYTES);
        assertEquals(1, single.size());
        assertEquals(3, single.getFirst().entries().size());

        // StreamCodec roundtrip verification
        ByteBuf raw = Unpooled.buffer();
        try {
            FriendlyByteBuf fbuf = new FriendlyByteBuf(raw);
            ChunkSyncBatchS2CPayload.STREAM_CODEC.encode(fbuf, single.getFirst());
            ChunkSyncBatchS2CPayload decoded = ChunkSyncBatchS2CPayload.STREAM_CODEC.decode(fbuf);
            assertEquals(chunkX, decoded.chunkX());
            assertEquals(chunkZ, decoded.chunkZ());
            assertEquals(3, decoded.entries().size());
            assertEquals(new BlockPos(49, 64, -112), decoded.entries().get(1).pos());
            assertEquals(120, decoded.entries().get(1).data().length);
        } finally {
            raw.release();
        }

        // 2. Tight byte budget (300 bytes) splits 3x ~133-byte entries into 2 batches (2 + 1)
        List<ChunkSyncBatchS2CPayload> split = ChunkSyncBatchS2CPayload.splitIntoBatches(chunkX, chunkZ, entries, 300);
        assertEquals(2, split.size());
        assertEquals(2, split.get(0).entries().size());
        assertEquals(1, split.get(1).entries().size());

        // 3. Single oversized entry exceeding maxBatchBytes still gets emitted in its own 1-entry packet
        List<ChunkSyncBatchS2CPayload.Entry> withHuge = List.of(
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(48, 64, -112), new byte[50]),
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(49, 64, -112), new byte[600]),
                new ChunkSyncBatchS2CPayload.Entry(new BlockPos(50, 64, -112), new byte[50])
        );
        List<ChunkSyncBatchS2CPayload> hugeSplit = ChunkSyncBatchS2CPayload.splitIntoBatches(chunkX, chunkZ, withHuge, 200);
        assertEquals(3, hugeSplit.size());
        assertEquals(600, hugeSplit.get(1).entries().getFirst().data().length);
    }
}
