package xyz.eaker.etlib.api.ui;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.eaker.etlib.ui.sync.SlotGroup;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.ISyncTransport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import xyz.eaker.etlib.ui.neoforge.ClientNetworkBridge;
import xyz.eaker.etlib.ui.neoforge.SyncActionC2SPayload;
import xyz.eaker.etlib.ui.neoforge.SyncValueS2CPayload;

/**
 * Base AbstractContainerMenu wired to ETLib's SyncManager over NeoForge CustomPacketPayload,
 * with built-in priority-driven SlotGroup quickMoveStack (Shift-click) transfer.
 */
public abstract class ETMenu extends AbstractContainerMenu {

    private static final Logger LOGGER = LoggerFactory.getLogger(ETMenu.class);

    public static final String GROUP_PLAYER_INVENTORY = "player_inventory";
    public static final String GROUP_PLAYER_HOTBAR = "player_hotbar";

    /**
     * Intercepts container slot clicks. Return {@code true} if consumed (skipping vanilla
     * {@code super.clicked}), or {@code false} to fall through to subsequent handlers / default behavior.
     */
    @FunctionalInterface
    public interface ISlotClickHandler {
        boolean onSlotClick(ETMenu menu, int slotId, int button, ContainerInput containerInput, Player player);
    }

    /**
     * Intercepts Shift-click ({@code quickMoveStack}) transfers.
     * Return {@code null} to decline handling and fall through to subsequent handlers / default
     * {@link SlotGroup} transfer; return any non-null {@link ItemStack} (including
     * {@link ItemStack#EMPTY}) to claim the transfer and return it directly to vanilla.
     */
    @FunctionalInterface
    public interface IQuickMoveHandler {
        ItemStack onQuickMove(ETMenu menu, Player player, int slotIndex);
    }

    protected final Player player;
    protected final SyncManager syncManager;

    private final Map<String, List<Integer>> groupSlotIndices = new LinkedHashMap<>();
    private final Map<Integer, String> slotToGroup = new HashMap<>();
    private final Map<String, ETSlot> namedSlots = new LinkedHashMap<>();

    private final List<ISlotClickHandler> slotClickHandlers = new ArrayList<>();
    private final List<BiPredicate<ItemStack, Slot>> pickAllPredicates = new ArrayList<>();
    private final List<IQuickMoveHandler> quickMoveHandlers = new ArrayList<>();
    private final List<Runnable> broadcastListeners = new ArrayList<>();
    private final List<Consumer<Player>> closeListeners = new ArrayList<>();
    private boolean closeListenersFired = false;

    protected ETMenu(MenuType<?> menuType, int containerId, Player player) {
        super(menuType, containerId);
        this.player = player;
        boolean isClient = player.level().isClientSide();
        this.syncManager = new SyncManager(isClient, new ISyncTransport() {
            @Override
            public void sendToClient(String key, byte[] payload) {
                if (player instanceof ServerPlayer serverPlayer) {
                    PacketDistributor.sendToPlayer(serverPlayer, new SyncValueS2CPayload(containerId, key, payload));
                }
            }

            @Override
            public void sendToServer(String key, byte[] payload) {
                if (player.level().isClientSide()) {
                    ClientNetworkBridge.sendToServer(new SyncActionC2SPayload(containerId, key, payload));
                }
            }
        });
    }

    public SyncManager syncManager() {
        return syncManager;
    }

    /**
     * Registers a slot-click interceptor (invoked in registration order; first returning {@code true} stops).
     * Returns an idempotent unregister handle suitable for dynamic tab cleanup.
     */
    public Runnable addSlotClickHandler(ISlotClickHandler handler) {
        Objects.requireNonNull(handler, "handler");
        slotClickHandlers.add(handler);
        return () -> slotClickHandlers.remove(handler);
    }

    /**
     * Registers an additional constraint for vanilla double-click collect ({@code canTakeItemForPickAll}).
     * Uses strict AND semantics: if {@code super}, {@link ETSlot#isAllowPickAll()}, or any predicate
     * returns {@code false}, the slot cannot be collected.
     */
    public Runnable addPickAllPredicate(BiPredicate<ItemStack, Slot> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        pickAllPredicates.add(predicate);
        return () -> pickAllPredicates.remove(predicate);
    }

    /**
     * Registers a custom Shift-click ({@code quickMoveStack}) handler (invoked in registration order;
     * first returning non-null claims the transfer). Returns an unregister handle.
     */
    public Runnable addQuickMoveHandler(IQuickMoveHandler handler) {
        Objects.requireNonNull(handler, "handler");
        quickMoveHandlers.add(handler);
        return () -> quickMoveHandlers.remove(handler);
    }

    /**
     * Registers a callback invoked at the start of {@link #broadcastChanges()}, strictly BEFORE
     * vanilla slot sync ({@code super.broadcastChanges()}) and {@code syncManager.broadcastChanges()}.
     */
    public Runnable addBroadcastListener(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        broadcastListeners.add(listener);
        return () -> broadcastListeners.remove(listener);
    }

    /**
     * Registers a session-close cleanup callback invoked once when {@link #removed(Player)} runs.
     */
    public Runnable addCloseListener(Consumer<Player> listener) {
        Objects.requireNonNull(listener, "listener");
        closeListeners.add(listener);
        return () -> closeListeners.remove(listener);
    }

    /**
     * Convenience overload of {@link #addCloseListener(Consumer)} for parameterless cleanup tasks.
     */
    public Runnable addCloseListener(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        return addCloseListener(p -> listener.run());
    }

    /**
     * Adds a container slot and binds it to a named SlotGroup for automatic Shift-click routing.
     */
    protected <S extends Slot> S addGroupedSlot(S slot, String groupName) {
        addSlot(slot);
        if (slot instanceof ETSlot etSlot && etSlot.slotKey() != null && !etSlot.slotKey().isEmpty()) {
            namedSlots.putIfAbsent(etSlot.slotKey(), etSlot);
        }
        if (groupName != null && !groupName.isEmpty()) {
            if (syncManager.slotGroup(groupName) == null) {
                syncManager.registerSlotGroup(new SlotGroup(groupName, 0));
            }
            groupSlotIndices.computeIfAbsent(groupName, k -> new ArrayList<>()).add(slot.index);
            slotToGroup.put(slot.index, groupName);
            if (slot instanceof ETSlot etSlot && etSlot.groupName() == null) {
                etSlot.group(groupName);
            }
        }
        return slot;
    }

    /**
     * Registers an {@link ETSlot} under a stable string key (append-only).
     * If a slot with {@code key} already exists, returns the existing slot without mutating
     * {@code AbstractContainerMenu.slots}.
     */
    protected ETSlot addNamedSlot(String key, ETSlot slot, String groupName) {
        ETSlot existing = namedSlots.get(key);
        if (existing != null) {
            return existing;
        }
        slot.key(key);
        namedSlots.put(key, slot);
        return addGroupedSlot(slot, groupName);
    }

    /**
     * Append-only slot lookup/creation by stable string key (safe across dynamic tab rebuilds).
     */
    protected ETSlot getOrCreateSlot(String key, java.util.function.Supplier<ETSlot> factory, String groupName) {
        ETSlot existing = namedSlots.get(key);
        if (existing != null) {
            return existing;
        }
        ETSlot created = factory.get();
        created.key(key);
        namedSlots.put(key, created);
        return addGroupedSlot(created, groupName);
    }

    public ETSlot slotByKey(String key) {
        return key != null ? namedSlots.get(key) : null;
    }

    public int slotIndexByKey(String key) {
        ETSlot slot = slotByKey(key);
        return slot != null ? slot.index : -1;
    }

    /**
     * Registers standard 27-slot player inventory + 9-slot hotbar whose coordinates are
     * automatically synced from layout by {@link ETContainerScreen}.
     */
    protected void addPlayerInventorySlots(Inventory playerInventory) {
        addPlayerInventorySlots(playerInventory, 0, 0);
    }

    /**
     * Registers standard 27-slot player inventory + 9-slot hotbar with default priorities.
     */
    protected void addPlayerInventorySlots(Inventory playerInventory, int startX, int startY) {
        if (syncManager.slotGroup(GROUP_PLAYER_INVENTORY) == null) {
            syncManager.registerSlotGroup(new SlotGroup(GROUP_PLAYER_INVENTORY, 0));
        }
        if (syncManager.slotGroup(GROUP_PLAYER_HOTBAR) == null) {
            syncManager.registerSlotGroup(new SlotGroup(GROUP_PLAYER_HOTBAR, -10));
        }
        // Main 3x9 inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int idx = row * 9 + col;
                addNamedSlot(
                        "player_inv_" + idx,
                        new ETSlot(playerInventory, idx + 9, startX + col * 18, startY + row * 18),
                        GROUP_PLAYER_INVENTORY
                );
            }
        }
        // Hotbar 1x9 (4px gap below inventory, standard MC layout)
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            addNamedSlot(
                    "player_hotbar_" + col,
                    new ETSlot(playerInventory, col, startX + col * 18, hotbarY),
                    GROUP_PLAYER_HOTBAR
            );
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput containerInput, Player player) {
        if (!slotClickHandlers.isEmpty()) {
            for (ISlotClickHandler handler : List.copyOf(slotClickHandlers)) {
                if (handler.onSlotClick(this, slotId, button, containerInput, player)) {
                    return;
                }
            }
        }
        super.clicked(slotId, button, containerInput, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        if (!super.canTakeItemForPickAll(stack, slot)) {
            return false;
        }
        if (slot instanceof ETSlot etSlot && !etSlot.isAllowPickAll()) {
            return false;
        }
        if (!pickAllPredicates.isEmpty()) {
            for (BiPredicate<ItemStack, Slot> predicate : List.copyOf(pickAllPredicates)) {
                if (!predicate.test(stack, slot)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!quickMoveHandlers.isEmpty()) {
            for (IQuickMoveHandler handler : List.copyOf(quickMoveHandlers)) {
                ItemStack handled = handler.onQuickMove(this, player, index);
                if (handled != null) {
                    return handled;
                }
            }
        }
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot sourceSlot = slots.get(index);
        if (!sourceSlot.isActive() || !sourceSlot.hasItem() || !sourceSlot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }

        String sourceGroup = slotToGroup.get(index);
        if (sourceGroup == null) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = sourceSlot.getItem().copy();
        ItemStack originalCopy = stack.copy();
        boolean moved = false;

        boolean fromPlayer = isPlayerGroup(sourceGroup);
        List<SlotGroup> candidates = syncManager.targetSlotGroupsFor(sourceGroup);

        if (!fromPlayer) {
            // Machine slot -> player inventory / hotbar only (never bounce across other machine groups).
            // Collect all player target slots first so Pass 1 merges into existing stacks across both
            // inventory and hotbar before Pass 2 fills empty slots.
            List<Integer> playerTargets = new ArrayList<>();
            for (SlotGroup targetGroup : candidates) {
                if (!isPlayerGroup(targetGroup.name())) continue;
                List<Integer> indices = groupSlotIndices.get(targetGroup.name());
                if (indices != null) {
                    playerTargets.addAll(indices);
                }
            }
            if (!playerTargets.isEmpty() && moveIntoActiveSlots(stack, playerTargets)) {
                moved = true;
            }
        } else {
            // Player inventory / hotbar -> machine groups first (by descending priority),
            // then fall back to the other player group (inventory <-> hotbar).
            for (SlotGroup targetGroup : candidates) {
                if (isPlayerGroup(targetGroup.name())) continue;
                List<Integer> targetIndices = groupSlotIndices.get(targetGroup.name());
                if (targetIndices == null || targetIndices.isEmpty()) continue;
                if (moveIntoActiveSlots(stack, targetIndices)) {
                    moved = true;
                }
                if (stack.isEmpty()) {
                    break;
                }
            }
            if (!stack.isEmpty()) {
                for (SlotGroup targetGroup : candidates) {
                    if (!isPlayerGroup(targetGroup.name())) continue;
                    List<Integer> targetIndices = groupSlotIndices.get(targetGroup.name());
                    if (targetIndices == null || targetIndices.isEmpty()) continue;
                    if (moveIntoActiveSlots(stack, targetIndices)) {
                        moved = true;
                    }
                    if (stack.isEmpty()) {
                        break;
                    }
                }
            }
        }

        if (!moved || stack.getCount() == originalCopy.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            sourceSlot.setByPlayer(ItemStack.EMPTY);
        } else {
            sourceSlot.setByPlayer(stack);
        }
        int movedCount = originalCopy.getCount() - stack.getCount();
        sourceSlot.onTake(player, originalCopy.copyWithCount(movedCount));
        return originalCopy;
    }

    private static boolean isPlayerGroup(String groupName) {
        return GROUP_PLAYER_INVENTORY.equals(groupName) || GROUP_PLAYER_HOTBAR.equals(groupName);
    }

    /**
     * Active-slot-aware item transfer (skips slots hidden on inactive dynamic tabs).
     * Writes updated stacks back through {@link Slot#setByPlayer(ItemStack)} so containers
     * returning defensive copies from {@link Slot#getItem()} stay consistent.
     */
    private boolean moveIntoActiveSlots(ItemStack stack, List<Integer> targetIndices) {
        boolean movedAny = false;

        // Pass 1: merge into existing matching stacks
        if (stack.isStackable()) {
            for (int slotIdx : targetIndices) {
                if (stack.isEmpty()) break;
                Slot target = slots.get(slotIdx);
                if (!target.isActive() || !target.mayPlace(stack)) continue;
                ItemStack existing = target.getItem();
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(stack, existing)) {
                    int maxLimit = Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize());
                    int space = maxLimit - existing.getCount();
                    if (space > 0) {
                        int transfer = Math.min(space, stack.getCount());
                        ItemStack merged = existing.copy();
                        merged.grow(transfer);
                        target.setByPlayer(merged);
                        stack.shrink(transfer);
                        movedAny = true;
                    }
                }
            }
        }

        // Pass 2: fill empty slots
        if (!stack.isEmpty()) {
            for (int slotIdx : targetIndices) {
                if (stack.isEmpty()) break;
                Slot target = slots.get(slotIdx);
                if (!target.isActive() || !target.mayPlace(stack)) continue;
                if (target.getItem().isEmpty()) {
                    int maxLimit = Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize());
                    int transfer = Math.min(maxLimit, stack.getCount());
                    if (transfer > 0) {
                        target.setByPlayer(stack.split(transfer));
                        movedAny = true;
                    }
                }
            }
        }

        return movedAny;
    }

    @Override
    public void broadcastChanges() {
        if (!broadcastListeners.isEmpty()) {
            for (Runnable listener : List.copyOf(broadcastListeners)) {
                try {
                    listener.run();
                } catch (RuntimeException e) {
                    LOGGER.warn("Exception in ETMenu broadcast listener", e);
                }
            }
        }
        super.broadcastChanges();
        syncManager.broadcastChanges();
    }

    @Override
    public void removed(Player player) {
        try {
            if (!closeListenersFired) {
                closeListenersFired = true;
                if (!closeListeners.isEmpty()) {
                    for (Consumer<Player> listener : List.copyOf(closeListeners)) {
                        try {
                            listener.accept(player);
                        } catch (RuntimeException e) {
                            LOGGER.warn("Exception in ETMenu close listener", e);
                        }
                    }
                }
            }
        } finally {
            super.removed(player);
        }
    }
}
