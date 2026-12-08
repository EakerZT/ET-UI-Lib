package xyz.eaker.etlib.api.ui;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import xyz.eaker.etlib.api.ETValueRegistry;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.UITheme;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.SlotGroup;
import xyz.eaker.etlib.ui.sync.SyncAction;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.SyncValue;
import xyz.eaker.etlib.ui.sync.SyncedRowWindow;
import xyz.eaker.etlib.ui.sync.SyncedTabScope;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.GhostFluidSlot;
import xyz.eaker.etlib.ui.widget.GhostItemSlot;
import xyz.eaker.etlib.ui.widget.ScrollBar;
import xyz.eaker.etlib.ui.widget.ScrollableSlotGrid;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import xyz.eaker.etlib.ui.neoforge.ETDynamicMenu;
import xyz.eaker.etlib.ui.neoforge.ETDynamicScreen;
import xyz.eaker.etlib.ui.neoforge.NeoForgeGhostSlots;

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

    /**
     * Convenience accessor for the current level's registry lookup provider (for {@link ETValueRegistry}).
     */
    public HolderLookup.Provider registries() {
        return player != null && player.level() != null ? player.level().registryAccess() : null;
    }

    /**
     * Resolves a UI {@link ISyncCodec} for any built-in or custom type registered in {@link ETValueRegistry}.
     */
    public <T> ISyncCodec<T> syncCodec(Class<T> type) {
        return ETValueRegistry.toSyncCodec(type, registries());
    }

    /**
     * Resolves a UI {@link ISyncCodec} for any type registered in {@link ETValueRegistry} with a fallback value.
     */
    public <T> ISyncCodec<T> syncCodec(Class<T> type, T fallbackValue) {
        return ETValueRegistry.toSyncCodec(type, registries(), fallbackValue);
    }

    /**
     * Creates a NeoForge-wired {@link GhostItemSlot} bound to the player's carried cursor stack,
     * native item rendering, and vanilla item tooltip.
     */
    public GhostItemSlot<ItemStack> ghostItemSlot(Supplier<ItemStack> sampleSupplier, Consumer<ItemStack> onSetSample) {
        return NeoForgeGhostSlots.itemSlot(player, sampleSupplier, onSetSample);
    }

    /**
     * Creates a NeoForge-wired {@link GhostFluidSlot} bound to the player's carried cursor stack,
     * standard fluid container extraction, {@code fluid_slot.png} theme frame, native fluid rendering, and tooltip.
     */
    public GhostFluidSlot<FluidStack> ghostFluidSlot(Supplier<FluidStack> sampleSupplier, Consumer<FluidStack> onSetSample) {
        return NeoForgeGhostSlots.fluidSlot(player, sampleSupplier, onSetSample);
    }

    /**
     * Creates a NeoForge-wired {@link GhostFluidSlot} with a custom mod-specific fluid container extractor.
     */
    public GhostFluidSlot<FluidStack> ghostFluidSlot(
            Supplier<FluidStack> sampleSupplier,
            Consumer<FluidStack> onSetSample,
            Function<ItemStack, FluidStack> customItemExtractor
    ) {
        return NeoForgeGhostSlots.fluidSlot(player, sampleSupplier, onSetSample, customItemExtractor);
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

    // --- Server-authoritative tab scopes ---

    /**
     * Creates a server-authoritative tab scope backed by a bidirectional {@link SyncValue}{@code <String>}.
     */
    public TabScope tabScope(String syncKey, String initialTabId) {
        return tabScope(syncKey, initialTabId, null);
    }

    /**
     * Creates a server-authoritative tab scope with a server-side validation predicate for tab switches.
     */
    public TabScope tabScope(String syncKey, String initialTabId, Predicate<String> canSelectTab) {
        return new TabScope(new SyncedTabScope(syncManager, syncKey, initialTabId, canSelectTab));
    }

    /**
     * Container-aware wrapper around {@link SyncedTabScope} that scopes registered {@link ETSlot}s,
     * {@link SyncAction}s, click handlers, and Shift-click handlers to the active server tab.
     */
    public final class TabScope {
        private final SyncedTabScope delegate;

        private TabScope(SyncedTabScope delegate) {
            this.delegate = delegate;
        }

        public SyncedTabScope synced() {
            return delegate;
        }

        public String activeTabId() {
            return delegate.activeTabId();
        }

        public State<String> activeTabState() {
            return delegate.activeTabState();
        }

        public boolean isActive(String tabId) {
            return delegate.isActive(tabId);
        }

        public void select(String tabId) {
            delegate.select(tabId);
        }

        public Runnable bind(DynamicTabController controller) {
            return delegate.bindController(controller);
        }

        public TabHandle forTab(String tabId) {
            return new TabHandle(Objects.requireNonNull(tabId, "tabId"));
        }

        public final class TabHandle {
            private final String tabId;

            private TabHandle(String tabId) {
                this.tabId = tabId;
            }

            public String tabId() {
                return tabId;
            }

            public boolean isActive() {
                return delegate.isActive(tabId);
            }

            /**
             * Registers a named slot and binds its server/client activation to this tab.
             */
            public ETSlot addNamedSlot(String key, ETSlot slot, String groupName) {
                Objects.requireNonNull(slot, "slot");
                slot.andActiveWhen(() -> delegate.isActive(tabId));
                return ETUIContext.this.addNamedSlot(key, slot, groupName);
            }

            /**
             * Gets or creates a named slot whose activation is bound to this tab.
             */
            public ETSlot getOrCreateSlot(String key, Supplier<ETSlot> factory, String groupName) {
                return ETUIContext.this.getOrCreateSlot(key, () -> {
                    ETSlot created = factory.get();
                    created.andActiveWhen(() -> delegate.isActive(tabId));
                    return created;
                }, groupName);
            }

            /**
             * Registers a tab-scoped {@link SyncAction} guarded by {@link #isActive()}.
             */
            public <T> SyncAction<T> syncAction(String key, ISyncCodec<T> codec, Consumer<T> handler) {
                return delegate.tabAction(tabId, key, codec, handler);
            }

            /**
             * Registers a parameterless tab-scoped {@link SyncAction} guarded by {@link #isActive()}.
             */
            public SyncAction<Void> syncAction(String key, Runnable handler) {
                return delegate.tabAction(tabId, key, handler);
            }

            /**
             * Registers a tab-namespaced {@link SyncValue}.
             */
            public <T> SyncValue<T> syncValue(String key, SyncValue<T> value) {
                return delegate.tabValue(tabId, key, value);
            }

            /**
             * Registers a slot-click handler that only executes while this tab is active.
             */
            public Runnable onSlotClick(ETMenu.ISlotClickHandler handler) {
                Objects.requireNonNull(handler, "handler");
                return ETUIContext.this.onSlotClick((menu, slotId, button, input, p) ->
                        delegate.isActive(tabId) && handler.onSlotClick(menu, slotId, button, input, p));
            }

            /**
             * Registers a Shift-click handler that only executes while this tab is active.
             */
            public Runnable onQuickMove(ETMenu.IQuickMoveHandler handler) {
                Objects.requireNonNull(handler, "handler");
                return ETUIContext.this.onQuickMove((menu, p, index) ->
                        delegate.isActive(tabId) ? handler.onQuickMove(menu, p, index) : null);
            }
        }
    }

    // --- Real-inventory scrollable slot grid ---

    /**
     * Binds an existing list of named {@link ETSlot}s to a synchronized {@link SyncedRowWindow}
     * so server-side slot activation and client-side wheel/scrollbar scrolling share one row index.
     */
    public ScrollableSlotGridBinding scrollableSlotGrid(
            String syncKey,
            List<ETSlot> slots,
            String groupName,
            int columns,
            int visibleRows
    ) {
        Objects.requireNonNull(slots, "slots");
        SyncedRowWindow window = new SyncedRowWindow(syncManager, syncKey, slots.size(), columns, visibleRows);
        List<String> keys = new ArrayList<>(slots.size());
        for (int i = 0; i < slots.size(); i++) {
            ETSlot slot = Objects.requireNonNull(slots.get(i), "slot at index " + i);
            final int itemIndex = i;
            slot.andActiveWhen(() -> window.isItemVisible(itemIndex));
            String key = slot.slotKey();
            if (key == null || key.isEmpty()) {
                throw new IllegalArgumentException("ScrollableSlotGrid requires named ETSlot keys (missing key at index " + i + ")");
            }
            keys.add(key);
        }
        return new ScrollableSlotGridBinding(window, keys, groupName);
    }

    /**
     * Registers {@code count} consecutive slots from {@code container} (starting at {@code startIndex})
     * under {@code keyPrefix + i} in {@code groupName} and binds them to a synchronized scrollable grid.
     */
    public ScrollableSlotGridBinding scrollableSlotGrid(
            String syncKey,
            Container container,
            int startIndex,
            int count,
            String keyPrefix,
            String groupName,
            int columns,
            int visibleRows
    ) {
        return scrollableSlotGrid(syncKey, container, startIndex, count, keyPrefix, groupName, columns, visibleRows, null);
    }

    /**
     * Registers {@code count} consecutive slots from {@code container} with an optional per-slot customizer
     * (e.g. {@code canPlace} / {@code maxSize}) and binds them to a synchronized scrollable grid.
     */
    public ScrollableSlotGridBinding scrollableSlotGrid(
            String syncKey,
            Container container,
            int startIndex,
            int count,
            String keyPrefix,
            String groupName,
            int columns,
            int visibleRows,
            Consumer<ETSlot> slotCustomizer
    ) {
        Objects.requireNonNull(container, "container");
        Objects.requireNonNull(keyPrefix, "keyPrefix");
        List<ETSlot> registered = new ArrayList<>(Math.max(0, count));
        for (int i = 0; i < count; i++) {
            ETSlot slot = new ETSlot(container, startIndex + i);
            if (slotCustomizer != null) {
                slotCustomizer.accept(slot);
            }
            registered.add(addNamedSlot(keyPrefix + i, slot, groupName));
        }
        return scrollableSlotGrid(syncKey, registered, groupName, columns, visibleRows);
    }

    /**
     * Handle returned by {@link #scrollableSlotGrid} exposing both the synchronized {@link SyncedRowWindow}
     * and client widget/scrollbar factories.
     */
    public static final class ScrollableSlotGridBinding {
        private final SyncedRowWindow window;
        private final List<String> slotKeys;
        private final String groupName;
        private ScrollableSlotGrid cachedWidget;

        private ScrollableSlotGridBinding(SyncedRowWindow window, List<String> slotKeys, String groupName) {
            this.window = window;
            this.slotKeys = List.copyOf(slotKeys);
            this.groupName = groupName;
        }

        public SyncedRowWindow window() {
            return window;
        }

        public List<String> slotKeys() {
            return slotKeys;
        }

        public ScrollableSlotGrid widget() {
            if (cachedWidget == null) {
                cachedWidget = ScrollableSlotGrid.ofKeys(window, slotKeys, groupName);
            }
            return cachedWidget;
        }

        public ScrollBar scrollBar() {
            return ETUI.scrollBar(widget());
        }

        public UIElement scrollBarEar(int height) {
            return ETUI.scrollBarEar(widget(), height);
        }
    }
}
