package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.IGhostDropTarget;
import xyz.eaker.etlib.ui.core.ObservableList;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.widget.AbstractSlotWidget;
import xyz.eaker.etlib.ui.widget.FluidSlotWidget;
import xyz.eaker.etlib.ui.widget.GhostFluidSlot;
import xyz.eaker.etlib.ui.widget.GhostItemSlot;
import xyz.eaker.etlib.ui.widget.SlotWidget;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.ui.widget.VirtualScrollList;
import xyz.eaker.etlib.ui.widget.VirtualStorageSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WidgetsBatch2Test {

    private static IUICanvas noopCanvas() {
        return new IUICanvas() {
            @Override public void fillRect(int x, int y, int width, int height, int argb) {}
            @Override public void drawBorder(int x, int y, int width, int height, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
        };
    }

    @Test
    void slotWidgetHintOverlayRespectsWhenEmptyAndAlwaysModesPlusForegroundOverlay() {
        AtomicReference<Object> item = new AtomicReference<>(null);
        AtomicInteger hintDraws = new AtomicInteger();
        AtomicInteger fgDraws = new AtomicInteger();

        SlotWidget slot = ETUI.slot("battery_slot");
        slot.bindResourceSupplier(item::get)
                .hintOverlay((c, r) -> hintDraws.incrementAndGet(), AbstractSlotWidget.HintMode.WHEN_EMPTY)
                .foregroundOverlay((c, r) -> fgDraws.incrementAndGet());

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), slot));
        root.resize(200, 100);
        root.layoutIfNeeded();

        IUICanvas canvas = noopCanvas();
        // Empty slot draws both hint overlay and foreground overlay
        root.renderBase(canvas);
        assertEquals(1, hintDraws.get());
        assertEquals(1, fgDraws.get());

        // Non-empty slot hides WHEN_EMPTY hint overlay, keeps foreground overlay
        item.set("BatteryItem");
        root.renderBase(canvas);
        assertEquals(1, hintDraws.get());
        assertEquals(2, fgDraws.get());

        // ALWAYS mode draws hint even when non-empty
        slot.hintOverlay((c, r) -> hintDraws.incrementAndGet(), AbstractSlotWidget.HintMode.ALWAYS);
        root.renderBase(canvas);
        assertEquals(2, hintDraws.get());
    }

    @Test
    void fluidSlotFormatsUnitsAndReportsHoveredResource() {
        State<String> fluid = State.of("water");
        State<Long> amount = State.of(2500L);
        AtomicInteger interacts = new AtomicInteger();

        FluidSlotWidget<String> slot = ETUI.fluidSlot(fluid::get, amount::get, () -> 16000L)
                .onInteract(e -> interacts.incrementAndGet());

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), slot));
        root.resize(200, 100);
        root.layoutIfNeeded();

        assertEquals(2500f / 16000f, slot.fillRatio(), 0.001f);
        assertEquals("500", FluidSlotWidget.formatFluidAmount(500));
        assertEquals("2K", FluidSlotWidget.formatFluidAmount(2000));
        assertEquals("2.5K", FluidSlotWidget.formatFluidAmount(2500));
        assertEquals("1M", FluidSlotWidget.formatFluidAmount(1_000_000));
        assertEquals("1G", FluidSlotWidget.formatFluidAmount(1_000_000_000L));
        assertEquals("1mB", FluidSlotWidget.formatFluidAmount(1, true, true));
        assertEquals("1KmB", FluidSlotWidget.formatFluidAmount(1_000, true, true));
        assertEquals("2.5KmB", FluidSlotWidget.formatFluidAmount(2_500, true, true));
        assertEquals("1MmB", FluidSlotWidget.formatFluidAmount(1_000_000, true, true));
        assertEquals("1GmB", FluidSlotWidget.formatFluidAmount(1_000_000_000L, true, true));
        assertEquals("1TmB", FluidSlotWidget.formatFluidAmount(1_000_000_000_000L, true, true));
        assertEquals("2500", FluidSlotWidget.formatFluidAmount(2_500, false, false));
        assertEquals("2500mB", FluidSlotWidget.formatFluidAmount(2_500, true, false));

        // Hover reports fluid resource to UIRoot.hoveredResource() and keeps DEFAULT cursor (not POINTER)
        double cx = slot.globalRect().x() + 9;
        double cy = slot.globalRect().y() + 9;
        root.onMouseMove(cx, cy);
        assertEquals("water", root.hoveredResource());
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.DEFAULT, slot.resolvedCursor());

        // Clicking invokes interact callback
        root.onMouseDown(cx, cy, 0);
        root.onMouseUp(cx, cy, 0);
        assertEquals(1, interacts.get());

        // Empty tank returns null hovered resource
        amount.set(0L);
        assertNull(root.hoveredResource());
    }

    @Test
    void ghostItemAndFluidSlotsSupportClickSetClearRejectAndJivDropTargets() {
        State<String> itemFilter = State.of(null);
        State<String> carriedItem = State.of("iron_ingot");
        AtomicInteger wheelDelta = new AtomicInteger();

        GhostItemSlot<String> itemSlot = ETUI.ghostItemSlot(itemFilter::get, itemFilter::set)
                .carriedItemSupplier(carriedItem::get)
                .onWheelAdjust(wheelDelta::addAndGet);

        State<String> fluidFilter = State.of(null);
        State<Object> carriedForFluid = State.of("not_a_fluid_item");
        GhostFluidSlot<String> fluidSlot = ETUI.ghostFluidSlot(fluidFilter::get, fluidFilter::set)
                .carriedStackSupplier(carriedForFluid::get)
                .fluidExtractor(raw -> raw instanceof String s && s.startsWith("fluid:") ? s.substring(6) : null);

        UIRoot root = new UIRoot(ETUI.row(r -> r.gap(4).padding(10), itemSlot, fluidSlot));
        root.resize(200, 100);
        root.layoutIfNeeded();

        // Both ghost slots appear in UIRoot.ghostDropTargets()
        List<IGhostDropTarget> targets = root.ghostDropTargets();
        assertEquals(2, targets.size());

        // Left click ghost item slot with carried item -> sets sample
        double ix = itemSlot.globalRect().x() + 9;
        double iy = itemSlot.globalRect().y() + 9;
        root.onMouseDown(ix, iy, 0);
        root.onMouseUp(ix, iy, 0);
        assertEquals("iron_ingot", itemFilter.get());

        // Wheel scroll adjusts sample
        root.onMouseScroll(ix, iy, 0, 1.0);
        assertEquals(1, wheelDelta.get());

        // Right click clears sample
        root.onMouseDown(ix, iy, 1);
        root.onMouseUp(ix, iy, 1);
        assertNull(itemFilter.get());

        // JIV ghost drop sets item sample
        assertTrue(itemSlot.acceptDrop("copper_ingot"));
        assertEquals("copper_ingot", itemFilter.get());

        // Ghost fluid slot rejects non-fluid item, accepts valid fluid drop
        double fx = fluidSlot.globalRect().x() + 9;
        double fy = fluidSlot.globalRect().y() + 9;
        root.onMouseDown(fx, fy, 0);
        root.onMouseUp(fx, fy, 0);
        assertNull(fluidFilter.get());
        assertFalse(fluidSlot.canAcceptDrop("plain_stone"));
        assertTrue(fluidSlot.acceptDrop("fluid:steam"));
        assertEquals("steam", fluidFilter.get());
    }

    @Test
    void virtualStorageSlotFormatsLongCountsAndVirtualScrollListMaterializesOnlyVisibleRows() {
        assertEquals("", VirtualStorageSlot.formatCompactCount(1));
        assertEquals("64", VirtualStorageSlot.formatCompactCount(64));
        assertEquals("1.5K", VirtualStorageSlot.formatCompactCount(1_500));
        assertEquals("2M", VirtualStorageSlot.formatCompactCount(2_000_000));
        assertEquals("3.5G", VirtualStorageSlot.formatCompactCount(3_500_000_000L));

        // 1,000 items in a 9-column virtual grid, viewport height = 54px (3 rows = 27 slots visible)
        List<String> initial = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            initial.add("item_" + i);
        }
        ObservableList<String> data = ObservableList.of(initial);
        VirtualScrollList<String> grid = ETUI.virtualScrollList(data, (idx, key) ->
                ETUI.virtualStorageSlot(() -> key, () -> (idx + 1) * 1000L)
        ).columns(9).rowHeight(18);
        grid.size(9 * 18, 3 * 18);

        var scrollBar = ETUI.scrollBar(grid);
        scrollBar.height(3 * 18);

        UIRoot root = new UIRoot(ETUI.row(r -> r.gap(4), grid, scrollBar));
        root.resize(300, 100);
        root.layoutIfNeeded();

        assertTrue(grid.canScroll());
        // Must only materialize visible rows (3-4 rows * 9 cols <= 36), NOT 1000 elements!
        assertTrue(grid.mountedItemCount() <= 36, "Expected O(visible) mounted items, got " + grid.mountedItemCount());
        assertTrue(grid.mountedItemCount() >= 27);

        // Scroll to bottom via ScrollBar -> progress syncs and mounted count stays O(visible)
        scrollBar.progressState().set(1.0f);
        root.layoutIfNeeded();
        assertTrue(grid.scrollOffsetState().get() > 1500f);
        assertTrue(grid.mountedItemCount() <= 36);
    }

    @Test
    void storageAndGhostItemSlotsUseDefaultCursorAndSilentClickByDefault() {
        AtomicInteger clickSoundCount = new AtomicInteger();
        AtomicInteger interactCount = new AtomicInteger();

        VirtualStorageSlot<String> silentSlot = ETUI.virtualStorageSlot(() -> "iron_ingot", () -> 64L)
                .onInteract(e -> interactCount.incrementAndGet());
        VirtualStorageSlot<String> soundSlot = ETUI.virtualStorageSlot(() -> "gold_ingot", () -> 32L)
                .onInteract(e -> interactCount.incrementAndGet())
                .playClickSound(true);
        GhostItemSlot<String> ghostItemSlot = ETUI.ghostItemSlot(() -> "copper_ingot", s -> {});

        UIRoot root = new UIRoot(ETUI.row(r -> r.gap(4).padding(10), silentSlot, soundSlot, ghostItemSlot));
        root.setClickSoundPlayer(clickSoundCount::incrementAndGet);
        root.resize(200, 100);
        root.layoutIfNeeded();

        assertEquals(UICursor.DEFAULT, silentSlot.resolvedCursor());
        assertEquals(UICursor.DEFAULT, soundSlot.resolvedCursor());
        assertEquals(UICursor.DEFAULT, ghostItemSlot.resolvedCursor());

        double sx = silentSlot.globalRect().x() + 9;
        double sy = silentSlot.globalRect().y() + 9;
        root.onMouseDown(sx, sy, 0);
        root.onMouseUp(sx, sy, 0);
        assertEquals(1, interactCount.get());
        assertEquals(0, clickSoundCount.get());

        double ax = soundSlot.globalRect().x() + 9;
        double ay = soundSlot.globalRect().y() + 9;
        root.onMouseDown(ax, ay, 0);
        root.onMouseUp(ax, ay, 0);
        assertEquals(2, interactCount.get());
        assertEquals(1, clickSoundCount.get());
    }
}
