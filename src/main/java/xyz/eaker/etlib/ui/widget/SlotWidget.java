package xyz.eaker.etlib.ui.widget;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Visual placeholder for a Minecraft container Slot (18x18).
 * Can reference a menu slot either by integer {@code slotIndex} or by stable string {@code slotKey}.
 * Inherits {@link AbstractSlotWidget} so it supports underlay hint icons (e.g. battery/mold when empty)
 * rendered cleanly beneath the vanilla item stack, plus foreground overlays.
 */
public class SlotWidget extends AbstractSlotWidget {

    private final int slotIndex;
    private final String slotKey;
    private final String slotGroup;
    private BiConsumer<Integer, Integer> positionSyncCallback;
    private Supplier<Object> resourceSupplier;

    public SlotWidget(int slotIndex) {
        this(slotIndex, null, null);
    }

    public SlotWidget(int slotIndex, String slotGroup) {
        this(slotIndex, null, slotGroup);
    }

    public SlotWidget(String slotKey) {
        this(-1, slotKey, null);
    }

    public SlotWidget(String slotKey, String slotGroup) {
        this(-1, slotKey, slotGroup);
    }

    private SlotWidget(int slotIndex, String slotKey, String slotGroup) {
        this.slotIndex = slotIndex;
        this.slotKey = slotKey;
        this.slotGroup = slotGroup;
        // Vanilla AbstractContainerScreen already draws slot hover highlight for real container slots
        highlightOnHover(false);
    }

    public int slotIndex() {
        return slotIndex;
    }

    public String slotKey() {
        return slotKey;
    }

    public String slotGroup() {
        return slotGroup;
    }

    public SlotWidget onPositionSync(BiConsumer<Integer, Integer> callback) {
        this.positionSyncCallback = callback;
        return this;
    }

    /**
     * Wired automatically by {@code ETContainerScreen} so {@link #isSlotEmpty()} and
     * {@link #hoveredResource()} reflect the live backing {@code ETSlot}.
     */
    public SlotWidget bindResourceSupplier(Supplier<Object> resourceSupplier) {
        this.resourceSupplier = resourceSupplier;
        return this;
    }

    @Override
    public Object hoveredResource() {
        return resourceSupplier != null ? resourceSupplier.get() : null;
    }

    @Override
    protected void onLayout(int globalX, int globalY) {
        if (positionSyncCallback != null) {
            positionSyncCallback.accept(globalX + 1, globalY + 1);
        }
    }
}
