package xyz.eaker.etuilib.neoforge;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import xyz.eaker.etuilib.render.UITheme;
import xyz.eaker.etuilib.sync.SlotGroup;
import xyz.eaker.etuilib.sync.SyncAction;
import xyz.eaker.etuilib.sync.SyncManager;
import xyz.eaker.etuilib.sync.SyncValue;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Context passed to {@link IETUIBaseHolder#buildUI(ETUIContext)} on both server and client.
 * Exposes locator data, {@link SyncManager} registration helpers, and container slot registration.
 */
public final class ETUIContext<D> {

    /**
     * Abstraction over container slot registration so {@link ETUIContext} can be driven by
     * {@link ETDynamicMenu} at runtime or by lightweight stubs in headless unit tests.
     */
    public interface ISlotRegistrar {
        <S extends Slot> S addGroupedSlot(S slot, String groupName);

        ETSlot addNamedSlot(String key, ETSlot slot, String groupName);

        ETSlot getOrCreateSlot(String key, Supplier<ETSlot> factory, String groupName);

        void addPlayerInventorySlots(Inventory playerInventory);
    }

    private final D data;
    private final Player player;
    private final Inventory playerInventory;
    private final boolean isClient;
    private final SyncManager syncManager;
    private final ISlotRegistrar slotRegistrar;
    private UITheme theme;

    public ETUIContext(
            D data,
            Player player,
            Inventory playerInventory,
            boolean isClient,
            SyncManager syncManager,
            ISlotRegistrar slotRegistrar
    ) {
        this.data = data;
        this.player = player;
        this.playerInventory = playerInventory;
        this.isClient = isClient;
        this.syncManager = Objects.requireNonNull(syncManager, "syncManager");
        this.slotRegistrar = Objects.requireNonNull(slotRegistrar, "slotRegistrar");
    }

    public D data() {
        return data;
    }

    public Player player() {
        return player;
    }

    public Inventory playerInventory() {
        return playerInventory;
    }

    public boolean isClient() {
        return isClient;
    }

    public SyncManager syncManager() {
        return syncManager;
    }

    public <T> SyncValue<T> syncValue(String key, SyncValue<T> value) {
        return syncManager.syncValue(key, value);
    }

    public <T> SyncAction<T> syncAction(String key, SyncAction<T> action) {
        return syncManager.syncAction(key, action);
    }

    public <T> SyncValue<T> syncTabValue(String tabId, String key, SyncValue<T> value) {
        return syncManager.syncTabValue(tabId, key, value);
    }

    public <T> SyncAction<T> syncTabAction(String tabId, String key, SyncAction<T> action) {
        return syncManager.syncTabAction(tabId, key, action);
    }

    public void registerSlotGroup(SlotGroup group) {
        syncManager.registerSlotGroup(group);
    }

    public <S extends Slot> S addGroupedSlot(S slot, String groupName) {
        return slotRegistrar.addGroupedSlot(slot, groupName);
    }

    public ETSlot addNamedSlot(String key, ETSlot slot, String groupName) {
        return slotRegistrar.addNamedSlot(key, slot, groupName);
    }

    public ETSlot getOrCreateSlot(String key, Supplier<ETSlot> factory, String groupName) {
        return slotRegistrar.getOrCreateSlot(key, factory, groupName);
    }

    public void addPlayerInventorySlots() {
        if (playerInventory == null) {
            throw new IllegalStateException("Player inventory is not available in this UI context");
        }
        slotRegistrar.addPlayerInventorySlots(playerInventory);
    }

    /**
     * Optional per-screen theme override applied when {@link ETDynamicScreen} initializes.
     */
    public ETUIContext<D> theme(UITheme theme) {
        this.theme = theme;
        return this;
    }

    public UITheme theme() {
        return theme;
    }
}
