package xyz.eaker.etuilib.neoforge;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Dynamic container Slot supporting:
 * <ul>
 *   <li>Layout-driven dynamic positioning ({@link #setPosition(int, int)}) via Access Transformer</li>
 *   <li>Conditional &amp; layout-aware activation ({@link #activeWhen}, {@link #setEnabled}, {@link #setClientLayoutActive})</li>
 *   <li>Runtime target container/slot rebinding ({@link #rebind(Container, int)} / {@link #unbind()})
 *       without mutating vanilla {@code AbstractContainerMenu.slots} indices</li>
 *   <li>Declarative placement/pickup validation ({@link #canPlace}, {@link #canTake}),
 *       per-slot stack size override ({@link #maxSize}), and {@link #onTake} / {@link #onChange} callbacks</li>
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
    private BiPredicate<Player, ItemStack> pickupFilter;
    private Integer fixedMaxSize;
    private ToIntFunction<ItemStack> dynamicMaxSize;
    private BiConsumer<Player, ItemStack> onTakeListener;
    private Consumer<ItemStack> onChangeListener;
    private boolean firingChange = false;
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

    /**
     * Composes an additional activation condition with any existing {@link #activeWhen(BooleanSupplier)}
     * using logical AND (used by tab scopes and scrollable slot grids without clobbering user conditions).
     */
    public ETSlot andActiveWhen(BooleanSupplier extraCondition) {
        if (extraCondition == null) {
            return this;
        }
        BooleanSupplier prev = this.activeCondition;
        this.activeCondition = prev == null
                ? extraCondition
                : () -> prev.getAsBoolean() && extraCondition.getAsBoolean();
        return this;
    }

    // --- Placement validation ---

    /**
     * Enables or disables placing any item into this slot (e.g. {@code canPlace(false)} for output slots).
     */
    public ETSlot canPlace(boolean allowed) {
        this.placeFilter = allowed ? null : stack -> false;
        return this;
    }

    /**
     * Restricts item placement using a custom predicate.
     */
    public ETSlot canPlace(Predicate<ItemStack> placeFilter) {
        this.placeFilter = placeFilter;
        return this;
    }

    /**
     * Restricts item placement to items matching any of the given {@link ItemLike}s.
     */
    public ETSlot canPlace(ItemLike... items) {
        return canPlace(items != null ? Arrays.asList(items) : List.of());
    }

    /**
     * Restricts item placement to stacks matching any of the given {@link ItemStack}s (item + components).
     */
    public ETSlot canPlace(ItemStack... stacks) {
        return canPlace(stacks != null ? Arrays.asList(stacks) : List.of());
    }

    /**
     * Restricts item placement to items belonging to {@code tag}.
     */
    public ETSlot canPlace(TagKey<Item> tag) {
        return canPlace(tag != null ? List.of(tag) : List.of());
    }

    /**
     * Restricts item placement to items matching {@code ingredient}.
     */
    public ETSlot canPlace(Ingredient ingredient) {
        return canPlace(ingredient != null ? List.of(ingredient) : List.of());
    }

    /**
     * Restricts item placement to a heterogeneous whitelist of entries.
     * Each element may be an {@link ItemLike}, {@link ItemStack} (matched by item + components),
     * {@link TagKey}{@code <Item>}, {@link Ingredient}, or {@link Predicate}{@code <ItemStack>}.
     * An empty collection rejects all items.
     */
    public ETSlot canPlace(Collection<?> allowed) {
        if (allowed == null || allowed.isEmpty()) {
            this.placeFilter = stack -> false;
            return this;
        }
        List<Predicate<ItemStack>> matchers = new ArrayList<>(allowed.size());
        for (Object entry : allowed) {
            Predicate<ItemStack> matcher = toPlaceMatcher(entry);
            if (matcher != null) {
                matchers.add(matcher);
            }
        }
        if (matchers.isEmpty()) {
            this.placeFilter = stack -> false;
        } else {
            List<Predicate<ItemStack>> snapshot = List.copyOf(matchers);
            this.placeFilter = stack -> {
                if (stack == null || stack.isEmpty()) return false;
                for (Predicate<ItemStack> matcher : snapshot) {
                    if (matcher.test(stack)) return true;
                }
                return false;
            };
        }
        return this;
    }

    @SuppressWarnings("unchecked")
    private static Predicate<ItemStack> toPlaceMatcher(Object entry) {
        if (entry == null) {
            return null;
        }
        if (entry instanceof ItemLike itemLike) {
            Item item = itemLike.asItem();
            return stack -> stack.is(item);
        }
        if (entry instanceof ItemStack ref) {
            if (ref.isEmpty()) return null;
            ItemStack copy = ref.copy();
            return stack -> ItemStack.isSameItemSameComponents(stack, copy);
        }
        if (entry instanceof TagKey<?> tagKey) {
            if (tagKey.isFor(Registries.ITEM)) {
                TagKey<Item> itemTag = (TagKey<Item>) tagKey;
                return stack -> stack.is(itemTag);
            }
            return null;
        }
        if (entry instanceof Ingredient ingredient) {
            return ingredient::test;
        }
        if (entry instanceof Predicate<?> predicate) {
            Predicate<ItemStack> itemPredicate = (Predicate<ItemStack>) predicate;
            return itemPredicate;
        }
        throw new IllegalArgumentException(
                "Unsupported canPlace entry type: " + entry.getClass().getName()
                        + " (expected ItemLike, ItemStack, TagKey<Item>, Ingredient, or Predicate<ItemStack>)");
    }

    /**
     * Alias for {@link #canPlace(Predicate)} retained for backward compatibility.
     */
    public ETSlot filter(Predicate<ItemStack> placeFilter) {
        return canPlace(placeFilter);
    }

    // --- Pickup validation ---

    /**
     * Enables or disables taking items from this slot (applies to both direct clicks and Shift-click).
     */
    public ETSlot canTake(boolean allowed) {
        this.pickupFilter = allowed ? null : (player, stack) -> false;
        return this;
    }

    /**
     * Restricts taking items from this slot using a player predicate (applies to clicks and Shift-click).
     */
    public ETSlot canTake(Predicate<Player> predicate) {
        this.pickupFilter = predicate != null ? (player, stack) -> predicate.test(player) : null;
        return this;
    }

    /**
     * Restricts taking items from this slot using a {@code (player, currentStack)} predicate.
     */
    public ETSlot canTake(BiPredicate<Player, ItemStack> predicate) {
        this.pickupFilter = predicate;
        return this;
    }

    // --- Stack size limit override ---

    /**
     * Overrides the maximum stack size accepted by this slot (e.g. {@code maxSize(1)} for mold/upgrade slots).
     */
    public ETSlot maxSize(int maxSize) {
        if (maxSize < 0) {
            throw new IllegalArgumentException("maxSize must be >= 0");
        }
        this.fixedMaxSize = maxSize;
        this.dynamicMaxSize = null;
        return this;
    }

    /**
     * Dynamically computes the maximum stack size accepted by this slot for a given {@link ItemStack}.
     */
    public ETSlot maxSize(ToIntFunction<ItemStack> maxSizeSupplier) {
        this.dynamicMaxSize = maxSizeSupplier;
        this.fixedMaxSize = null;
        return this;
    }

    // --- Slot lifecycle callbacks ---

    /**
     * Registers a callback invoked when a player takes an item from this slot (via click or Shift-click).
     */
    public ETSlot onTake(BiConsumer<Player, ItemStack> listener) {
        this.onTakeListener = listener;
        return this;
    }

    /**
     * Registers a callback invoked when this slot's contents change ({@link #setChanged()}).
     */
    public ETSlot onChange(Runnable listener) {
        this.onChangeListener = listener != null ? ignored -> listener.run() : null;
        return this;
    }

    /**
     * Registers a callback receiving the current {@link ItemStack} when this slot's contents change.
     */
    public ETSlot onChange(Consumer<ItemStack> listener) {
        this.onChangeListener = listener;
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
        if (!isBound() || !isActive() || !super.mayPickup(player)) {
            return false;
        }
        return pickupFilter == null || pickupFilter.test(player, getItem());
    }

    @Override
    public void onTake(Player player, ItemStack stack) {
        super.onTake(player, stack);
        if (onTakeListener != null) {
            onTakeListener.accept(player, stack);
        }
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
        if (onChangeListener != null && !firingChange) {
            firingChange = true;
            try {
                onChangeListener.accept(getItem());
            } finally {
                firingChange = false;
            }
        }
    }

    @Override
    public int getMaxStackSize() {
        if (!isBound()) {
            return 0;
        }
        if (fixedMaxSize != null) {
            return fixedMaxSize;
        }
        return targetContainer.getMaxStackSize();
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        if (!isBound()) {
            return 0;
        }
        int slotLimit;
        if (dynamicMaxSize != null) {
            slotLimit = Math.max(0, dynamicMaxSize.applyAsInt(stack));
        } else if (fixedMaxSize != null) {
            slotLimit = fixedMaxSize;
        } else {
            slotLimit = targetContainer.getMaxStackSize();
        }
        return Math.min(slotLimit, stack.getMaxStackSize());
    }

    @Override
    public ItemStack remove(int amount) {
        if (!isBound()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = targetContainer.removeItem(targetSlotIndex, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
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
