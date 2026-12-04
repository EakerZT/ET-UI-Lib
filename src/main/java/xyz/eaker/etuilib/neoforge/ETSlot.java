package xyz.eaker.etuilib.neoforge;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Dynamic container Slot supporting:
 * <ul>
 *   <li>Layout-driven dynamic positioning ({@link #setPosition(int, int)}) via Access Transformer</li>
 *   <li>Conditional & layout-aware activation ({@link #activeWhen}, {@link #setEnabled}, {@link #setClientLayoutActive})</li>
 *   <li>Runtime target container/slot rebinding ({@link #rebind(Container, int)} / {@link #unbind()})
 *       without mutating vanilla {@code AbstractContainerMenu.slots} indices</li>
 *   <li>Declarative item placement filtering and Shift-click group metadata</li>
 * </ul>
 */
public class ETSlot extends Slot {

    private static final Container EMPTY_CONTAINER = new SimpleContainer(0);
    public static final int OFFSCREEN_POS = -10000;

    private Container targetContainer;
    private int targetSlotIndex;

    private boolean logicalEnabled = true;
    private boolean clientLayoutActive = true;
    private boolean allowPickAll = true;
    private BooleanSupplier activeCondition;
    private Predicate<ItemStack> placeFilter;
    private String groupName;
    private String slotKey;

    public ETSlot(Container container, int slotIndex) {
        this(container, slotIndex, 0, 0);
    }

    public ETSlot(Container container, int slotIndex, int x, int y) {
        super(container != null ? container : EMPTY_CONTAINER, container != null ? slotIndex : 0, x, y);
        this.targetContainer = container;
        this.targetSlotIndex = slotIndex;
    }

    /**
     * Dynamically redirects this slot to another {@link Container} and slot index at runtime
     * without adding/removing entries from {@code AbstractContainerMenu.slots}.
     */
    public ETSlot rebind(Container container, int slotIndex) {
        this.targetContainer = container;
        this.targetSlotIndex = slotIndex;
        return this;
    }

    /**
     * Unbinds this slot from any backing container, making it inactive and empty until rebound.
     */
    public ETSlot unbind() {
        this.targetContainer = null;
        this.targetSlotIndex = -1;
        return this;
    }

    public boolean isBound() {
        return targetContainer != null && targetSlotIndex >= 0 && targetSlotIndex < targetContainer.getContainerSize();
    }

    public Container targetContainer() {
        return targetContainer;
    }

    public int targetSlotIndex() {
        return targetSlotIndex;
    }

    /**
     * Updates the vanilla {@link Slot#x} and {@link Slot#y} coordinates (relative to screen leftPos/topPos).
     */
    public ETSlot setPosition(int x, int y) {
        this.x = x;
        this.y = y;
        return this;
    }

    public ETSlot moveOffscreen() {
        this.x = OFFSCREEN_POS;
        this.y = OFFSCREEN_POS;
        return this;
    }

    public ETSlot setEnabled(boolean enabled) {
        this.logicalEnabled = enabled;
        return this;
    }

    public boolean isLogicalEnabled() {
        return logicalEnabled;
    }

    /**
     * Called by {@link ETContainerScreen} after layout to reflect whether the backing
     * {@link xyz.eaker.etuilib.widget.SlotWidget} is currently mounted and within clip bounds.
     */
    public void setClientLayoutActive(boolean active) {
        this.clientLayoutActive = active;
    }

    public boolean isClientLayoutActive() {
        return clientLayoutActive;
    }

    public ETSlot activeWhen(BooleanSupplier activeCondition) {
        this.activeCondition = activeCondition;
        return this;
    }

    public ETSlot filter(Predicate<ItemStack> placeFilter) {
        this.placeFilter = placeFilter;
        return this;
    }

    /**
     * Controls whether this slot participates in vanilla double-click collect ({@code PICKUP_ALL}).
     * Set to {@code false} for crafting output slots so double-clicking elsewhere does not pull from them.
     */
    public ETSlot allowPickAll(boolean allowPickAll) {
        this.allowPickAll = allowPickAll;
        return this;
    }

    public boolean isAllowPickAll() {
        return allowPickAll;
    }

    public ETSlot group(String groupName) {
        this.groupName = groupName;
        return this;
    }

    public String groupName() {
        return groupName;
    }

    public ETSlot key(String slotKey) {
        this.slotKey = slotKey;
        return this;
    }

    public String slotKey() {
        return slotKey;
    }

    @Override
    public boolean isActive() {
        if (!isBound() || !logicalEnabled || !clientLayoutActive) {
            return false;
        }
        return activeCondition == null || activeCondition.getAsBoolean();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        if (!isBound() || !isActive()) {
            return false;
        }
        if (placeFilter != null && !placeFilter.test(stack)) {
            return false;
        }
        return targetContainer.canPlaceItem(targetSlotIndex, stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return isBound() && isActive() && super.mayPickup(player);
    }

    @Override
    public ItemStack getItem() {
        if (!isBound()) {
            return ItemStack.EMPTY;
        }
        return targetContainer.getItem(targetSlotIndex);
    }

    @Override
    public void set(ItemStack stack) {
        if (!isBound()) return;
        targetContainer.setItem(targetSlotIndex, stack);
        setChanged();
    }

    @Override
    public void setByPlayer(ItemStack newStack, ItemStack oldStack) {
        if (!isBound()) return;
        set(newStack);
    }

    @Override
    public void setChanged() {
        if (targetContainer != null) {
            targetContainer.setChanged();
        }
    }

    @Override
    public int getMaxStackSize() {
        return isBound() ? targetContainer.getMaxStackSize() : 0;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isBound() ? Math.min(getMaxStackSize(), stack.getMaxStackSize()) : 0;
    }

    @Override
    public ItemStack remove(int amount) {
        if (!isBound()) {
            return ItemStack.EMPTY;
        }
        return targetContainer.removeItem(targetSlotIndex, amount);
    }

    @Override
    public boolean isSameInventory(Slot other) {
        if (other instanceof ETSlot otherEt) {
            return this.targetContainer != null && this.targetContainer == otherEt.targetContainer;
        }
        return this.targetContainer != null && this.targetContainer == other.container;
    }

    @Override
    public int getContainerSlot() {
        return targetSlotIndex;
    }
}
