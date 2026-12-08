package xyz.eaker.etlib.ui.sync;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Coordinates all client-server sync handlers for a container screen/menu.
 * Uses string keys (including namespaced dynamic tab keys like "tab:energy_hatch/voltage")
 * so dynamically adding/removing tabs never corrupts sync routing or vanilla Menu.slots.
 */
public class SyncManager {

    private final boolean isClient;
    private final ISyncTransport transport;
    private final Map<String, ISyncHandler> handlers = new LinkedHashMap<>();
    private final Map<String, SlotGroup> slotGroups = new LinkedHashMap<>();
    private boolean firstBroadcast = true;

    public SyncManager(boolean isClient, ISyncTransport transport) {
        this.isClient = isClient;
        this.transport = Objects.requireNonNull(transport);
    }

    public boolean isClient() {
        return isClient;
    }

    public <T> SyncValue<T> syncValue(String key, SyncValue<T> value) {
        value.bind(key, this);
        handlers.put(key, value);
        return value;
    }

    public <T> SyncAction<T> syncAction(String key, SyncAction<T> action) {
        action.bind(key, this);
        handlers.put(key, action);
        return action;
    }

    /**
     * Registers a value handler scoped to a dynamic tab ID so tabs can be added/removed freely at runtime.
     */
    public <T> SyncValue<T> syncTabValue(String tabId, String key, SyncValue<T> value) {
        return syncValue(tabKey(tabId, key), value);
    }

    /**
     * Registers a C2S action handler scoped to a dynamic tab ID.
     */
    public <T> SyncAction<T> syncTabAction(String tabId, String key, SyncAction<T> action) {
        return syncAction(tabKey(tabId, key), action);
    }

    public boolean hasHandler(String key) {
        return handlers.containsKey(key);
    }

    public void unregisterTab(String tabId) {
        String prefix = "tab:" + tabId + "/";
        handlers.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public void registerSlotGroup(SlotGroup group) {
        slotGroups.put(group.name(), group);
    }

    public SlotGroup slotGroup(String name) {
        return slotGroups.get(name);
    }

    /**
     * Returns shift-click destination slot groups ordered by descending priority,
     * excluding the source group itself and any group with allowShiftTransfer == false.
     */
    public java.util.List<SlotGroup> targetSlotGroupsFor(String sourceGroupName) {
        return slotGroups.values().stream()
                .filter(SlotGroup::allowShiftTransfer)
                .filter(g -> !Objects.equals(g.name(), sourceGroupName))
                .sorted(java.util.Comparator.comparingInt(SlotGroup::shiftClickPriority).reversed())
                .toList();
    }

    /**
     * Call from server AbstractContainerMenu#broadcastChanges().
     */
    public void broadcastChanges() {
        if (isClient) return;
        boolean force = firstBroadcast;
        firstBroadcast = false;
        for (Map.Entry<String, ISyncHandler> entry : handlers.entrySet()) {
            entry.getValue().detectAndSendChanges(entry.getKey(), transport, force);
        }
    }

    /**
     * Call on client when SyncValueS2CPayload arrives.
     */
    public void receiveFromServer(String key, byte[] payload) {
        ISyncHandler handler = handlers.get(key);
        if (handler != null) {
            handler.readFromServer(payload);
        }
    }

    /**
     * Call on server when SyncActionC2SPayload arrives.
     */
    public void receiveFromClient(String key, byte[] payload) {
        ISyncHandler handler = handlers.get(key);
        if (handler != null) {
            handler.handleClientAction(payload);
        }
    }

    void sendActionToServer(String key, byte[] payload) {
        transport.sendToServer(key, payload);
    }

    public static String tabKey(String tabId, String key) {
        return "tab:" + tabId + "/" + key;
    }
}
