package xyz.eaker.etlib.ui;

import xyz.eaker.etlib.ui.sync.SyncAction;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.ISyncTransport;
import xyz.eaker.etlib.ui.sync.SyncValue;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SyncManagerTest {

    @Test
    void serverAuthoritativeSyncValueAndClientActionRoundtrip() {
        AtomicInteger s2cPackets = new AtomicInteger();
        AtomicInteger serverAmperage = new AtomicInteger(2);

        SyncManager[] refs = new SyncManager[2]; // [0] = server, [1] = client
        ISyncTransport serverTransport = new ISyncTransport() {
            @Override
            public void sendToClient(String key, byte[] payload) {
                s2cPackets.incrementAndGet();
                refs[1].receiveFromServer(key, payload);
            }

            @Override
            public void sendToServer(String key, byte[] payload) {}
        };
        ISyncTransport clientTransport = new ISyncTransport() {
            @Override
            public void sendToClient(String key, byte[] payload) {}

            @Override
            public void sendToServer(String key, byte[] payload) {
                refs[0].receiveFromClient(key, payload);
            }
        };

        SyncManager serverSync = new SyncManager(false, serverTransport);
        SyncManager clientSync = new SyncManager(true, clientTransport);
        refs[0] = serverSync;
        refs[1] = clientSync;

        // Server clamps requested amperage into [1, 16]
        serverSync.syncTabValue("hatch", "amperage", SyncValue.readWrite(
                ISyncCodec.INT, 0,
                serverAmperage::get,
                requested -> serverAmperage.set(Math.max(1, Math.min(16, requested)))
        ));
        SyncValue<Integer> clientAmperage = clientSync.syncTabValue("hatch", "amperage", SyncValue.readWrite(
                ISyncCodec.INT, 0, null, null
        ));

        // Initial broadcast syncs 2 -> client
        serverSync.broadcastChanges();
        assertEquals(2, clientAmperage.get());
        assertEquals(1, s2cPackets.get());

        // Second broadcast with no changes sends 0 packets (dirty check)
        serverSync.broadcastChanges();
        assertEquals(1, s2cPackets.get());

        // Client requests invalid value 999 -> server clamps to 16 -> syncs back 16
        clientAmperage.requestChange(999);
        serverSync.broadcastChanges();
        assertEquals(16, serverAmperage.get());
        assertEquals(16, clientAmperage.get());
        assertEquals(2, s2cPackets.get());

        // Pure C2S SyncAction test
        AtomicInteger clearedCount = new AtomicInteger();
        serverSync.syncAction("clear_grid", new SyncAction<>(ISyncCodec.BOOLEAN, flag -> {
            if (flag) clearedCount.incrementAndGet();
        }));
        SyncAction<Boolean> clientClear = clientSync.syncAction("clear_grid", new SyncAction<>(ISyncCodec.BOOLEAN, b -> {}));

        clientClear.invoke(true);
        assertEquals(1, clearedCount.get());
    }

    enum RedstoneMode { IGNORED, HIGH, LOW }

    @Test
    void tabActionsUnregisterEnumCodecAndSlotGroupPriorities() {
        SyncManager[] refs = new SyncManager[2];
        ISyncTransport serverTransport = new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) { refs[1].receiveFromServer(key, payload); }
            @Override public void sendToServer(String key, byte[] payload) {}
        };
        ISyncTransport clientTransport = new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) {}
            @Override public void sendToServer(String key, byte[] payload) { refs[0].receiveFromClient(key, payload); }
        };

        SyncManager server = new SyncManager(false, serverTransport);
        SyncManager client = new SyncManager(true, clientTransport);
        refs[0] = server;
        refs[1] = client;

        // Enum codec + tab-scoped value & zero-arg action
        var modeRef = new java.util.concurrent.atomic.AtomicReference<>(RedstoneMode.IGNORED);
        var modeCodec = ISyncCodec.enumCodec(RedstoneMode.class);

        server.syncTabValue("cover_rs", "mode", SyncValue.readWrite(modeCodec, RedstoneMode.IGNORED, modeRef::get, modeRef::set));
        SyncValue<RedstoneMode> clientMode = client.syncTabValue("cover_rs", "mode", SyncValue.readWrite(modeCodec, RedstoneMode.IGNORED, null, null));

        AtomicInteger resetCalls = new AtomicInteger();
        server.syncTabAction("cover_rs", "reset", SyncAction.of(() -> {
            resetCalls.incrementAndGet();
            modeRef.set(RedstoneMode.IGNORED);
        }));
        SyncAction<Void> clientReset = client.syncTabAction("cover_rs", "reset", SyncAction.of(() -> {}));

        clientMode.requestChange(RedstoneMode.HIGH);
        server.broadcastChanges();
        assertEquals(RedstoneMode.HIGH, clientMode.get());

        clientReset.invoke();
        server.broadcastChanges();
        assertEquals(1, resetCalls.get());
        assertEquals(RedstoneMode.IGNORED, clientMode.get());

        // Unregistering tab removes both its SyncValue and SyncAction handlers
        assertTrue(server.hasHandler(SyncManager.tabKey("cover_rs", "mode")));
        assertTrue(server.hasHandler(SyncManager.tabKey("cover_rs", "reset")));
        server.unregisterTab("cover_rs");
        assertFalse(server.hasHandler(SyncManager.tabKey("cover_rs", "mode")));
        assertFalse(server.hasHandler(SyncManager.tabKey("cover_rs", "reset")));

        // SlotGroup priority ordering for Shift-click transfer
        server.registerSlotGroup(new xyz.eaker.etlib.ui.sync.SlotGroup("player_inventory", 0));
        server.registerSlotGroup(new xyz.eaker.etlib.ui.sync.SlotGroup("player_hotbar", -10));
        server.registerSlotGroup(new xyz.eaker.etlib.ui.sync.SlotGroup("machine_input", 100));
        server.registerSlotGroup(new xyz.eaker.etlib.ui.sync.SlotGroup("machine_output", 50, false));

        var targetsFromInv = server.targetSlotGroupsFor("player_inventory");
        assertEquals(
                java.util.List.of("machine_input", "player_hotbar"),
                targetsFromInv.stream().map(xyz.eaker.etlib.ui.sync.SlotGroup::name).toList()
        );
    }
}
