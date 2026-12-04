package xyz.eaker.etuilib.neoforge;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import xyz.eaker.etuilib.render.UITheme;
import xyz.eaker.etuilib.sync.SlotGroup;
import xyz.eaker.etuilib.sync.SyncAction;
import xyz.eaker.etuilib.sync.SyncManager;
import xyz.eaker.etuilib.sync.SyncValue;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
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

    /**
     * Abstraction over {@link ETMenu} container lifecycle and interaction hooks so
     * {@link ETUIContext} works both inside {@link ETDynamicMenu} and headless tests.
     */
    public interface IMenuHooks {
        IMenuHooks NOOP = new IMenuHooks() {
            private static final Runnable EMPTY = () -> {};
            @Override public Runnable addSlotClickHandler(ETMenu.ISlotClickHandler handler) { return EMPTY; }
            @Override public Runnable addPickAllPredicate(BiPredicate<ItemStack, Slot> predicate) { return EMPTY; }
            @Override public Runnable addQuickMoveHandler(ETMenu.IQuickMoveHandler handler) { return EMPTY; }
            @Override public Runnable addBroadcastListener(Runnable listener) { return EMPTY; }
            @Override public Runnable addCloseListener(Consumer<Player> listener) { return EMPTY; }
        };

        Runnable addSlotClickHandler(ETMenu.ISlotClickHandler handler);

        Runnable addPickAllPredicate(BiPredicate<ItemStack, Slot> predicate);

        Runnable addQuickMoveHandler(ETMenu.IQuickMoveHandler handler);

        Runnable addBroadcastListener(Runnable listener);

        Runnable addCloseListener(Consumer<Player> listener);
    }

    private final D data;
    private final Player player;
    private final Inventory playerInventory;
    private final boolean isClient;
    private final SyncManager syncManager;
    private final ISlotRegistrar slotRegistrar;
    private final IMenuHooks menuHooks;
    private UITheme theme;

    public ETUIContext(
            D data,
            Player player,
            Inventory playerInventory,
            boolean isClient,
            SyncManager syncManager,
            ISlotRegistrar slotRegistrar
    ) {
        this(data, player, playerInventory, isClient, syncManager, slotRegistrar, IMenuHooks.NOOP);
    }

    public ETUIContext(
            D data,
            Player player,
            Inventory playerInventory,
            boolean isClient,
            SyncManager syncManager,
            ISlotRegistrar slotRegistrar,
            IMenuHooks menuHooks
    ) {
        this.data = data;
        this.player = player;
        this.playerInventory = playerInventory;
        this.isClient = isClient;
        this.syncManager = Objects.requireNonNull(syncManager, "syncManager");
        this.slotRegistrar = Objects.requireNonNull(slotRegistrar, "slotRegistrar");
        this.menuHooks = menuHooks != null ? menuHooks : IMenuHooks.NOOP;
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
     * Registers a container slot-click interceptor (invoked in registration order; return {@code true}
     * to consume and skip vanilla {@code super.clicked}). Returns an unregister handle.
     */
    public Runnable onSlotClick(ETMenu.ISlotClickHandler handler) {
        return menuHooks.addSlotClickHandler(handler);
    }

    /**
     * Registers an additional AND-constraint for vanilla double-click collect ({@code PICKUP_ALL}).
     * Returning {@code false} excludes the slot from being collected. Returns an unregister handle.
     */
    public Runnable canTakeForPickAll(BiPredicate<ItemStack, Slot> predicate) {
        return menuHooks.addPickAllPredicate(predicate);
    }

    /**
     * Registers a custom Shift-click ({@code quickMoveStack}) handler.
     * Return {@code null} to fall through to subsequent handlers / default {@link SlotGroup} routing;
     * return any non-null {@link ItemStack} (including {@link ItemStack#EMPTY}) to claim the transfer.
     */
    public Runnable onQuickMove(ETMenu.IQuickMoveHandler handler) {
        return menuHooks.addQuickMoveHandler(handler);
    }

    /**
     * Registers a callback invoked at the start of {@link ETMenu#broadcastChanges()},
     * strictly BEFORE vanilla slot sync and {@link SyncManager#broadcastChanges()}.
     */
    public Runnable onBroadcastChanges(Runnable listener) {
        return menuHooks.addBroadcastListener(listener);
    }

    /**
     * Registers a menu-session close callback invoked once when {@link ETMenu#removed(Player)} runs.
     */
    public Runnable onClose(Consumer<Player> listener) {
        return menuHooks.addCloseListener(listener);
    }

    /**
     * Parameterless overload of {@link #onClose(Consumer)}.
     */
    public Runnable onClose(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        return menuHooks.addCloseListener(p -> listener.run());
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
