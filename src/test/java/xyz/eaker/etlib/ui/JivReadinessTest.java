package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.DragSession;
import xyz.eaker.etlib.ui.core.ObservableList;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.layout.AbsoluteLayout;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.Label;
import xyz.eaker.etlib.ui.widget.PagedGrid;
import xyz.eaker.etlib.ui.widget.Slider;
import xyz.eaker.etlib.ui.widget.TabEntry;
import xyz.eaker.etlib.ui.widget.TextField;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.ui.widget.WindowFrame;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies core framework primitives required for JIV (JEI-parity) UI migration:
 * AbsoluteLayout, WindowFrame tab configurability, PagedGrid exclusion zones,
 * UIRoot tick loop, and double-click event propagation.
 */
class JivReadinessTest {

    @Test
    void absoluteLayoutSupportsFixedPinnedAndDynamicRects() {
        UIElement slot = new UIElement().size(18, 18);
        UIElement searchBar = new UIElement().size(120, 16);
        UIElement sidebar = new UIElement();

        AbsoluteLayout rootLayout = ETUI.absolute(a -> a
                .put(slot, 24, 30)
                .putPinned(searchBar, null, null, 8, 6)
                .put(sidebar, () -> new Rect(300, 10, 90, 200))
        );

        UIRoot root = new UIRoot(rootLayout);
        root.resize(400, 240);
        root.layoutIfNeeded();

        assertEquals(new Rect(24, 30, 18, 18), slot.globalRect());
        assertEquals(new Rect(400 - 8 - 120, 240 - 6 - 16, 120, 16), searchBar.globalRect());
        assertEquals(new Rect(300, 10, 90, 200), sidebar.globalRect());
    }

    @Test
    void windowFrameSupportsTabSizeGapAlignmentAndTopAttachment() {
        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("craft", "Crafting", IDrawable.solid(0xFFFFFFFF), () -> new Label("Craft")),
                new TabEntry("smelt", "Smelting", IDrawable.solid(0xFFFFAA00), () -> new Label("Smelt"))
        );
        UIElement topBar = new UIElement().size(40, 16);

        WindowFrame frame = ETUI.window(w -> w
                .body(new UIElement().size(160, 100))
                .tabSize(24, 24)
                .tabGap(4)
                .tabAlign(Align.START)
                .topRightTabs(tabs)
                .topAttachment(topBar, 60)
        );

        UIRoot root = new UIRoot(frame);
        root.resize(400, 300);
        root.layoutIfNeeded();

        Rect panel = frame.mainPanelRect();
        assertEquals(160, panel.width());
        assertEquals(100, panel.height());

        // Top attachment positioned relative to panel top-left
        assertEquals(panel.x() + 60, topBar.globalRect().x());
        assertEquals(panel.y() - 16 + 3, topBar.globalRect().y());

        // Left-aligned 24x24 tabs with 4px gap start flush with panel.x()
        List<Rect> tabRects = root.occupiedRects().stream()
                .filter(r -> r.width() == 24 && r.height() == 24)
                .toList();
        assertEquals(2, tabRects.size());
        assertEquals(panel.x(), tabRects.get(0).x());
        assertEquals(panel.x() + 24 + 4, tabRects.get(1).x());
    }

    @Test
    void pagedGridSkipsExclusionZonesAndPagesCorrectly() {
        ObservableList<String> items = new ObservableList<>();
        for (int i = 0; i < 20; i++) {
            items.add("item_" + i);
        }

        // 3x3 grid area (54x54 with 18x18 cells) = 9 cells normally
        // Exclude top-left 2x1 cells -> 7 usable cells per page -> 3 pages (7, 7, 6)
        List<Rect> exclusions = new ArrayList<>();
        exclusions.add(new Rect(0, 0, 36, 18));

        PagedGrid<String> grid = ETUI.pagedGrid(items, (idx, val) -> new UIElement().id(val));
        grid.cellSize(18, 18)
                .exclusionRects(() -> exclusions)
                .size(54, 54);

        UIRoot root = new UIRoot(grid);
        root.resize(54, 54);
        root.layoutIfNeeded();

        assertEquals(7, grid.pageSize());
        assertEquals(3, grid.totalPages());
        assertEquals(0, grid.currentPage());
        assertEquals(7, grid.mountedItemCount());

        // First mounted item should be at col=2, row=0 -> (36, 0) because (0,0) and (18,0) are excluded
        assertEquals(new Rect(36, 0, 18, 18), grid.children().get(0).globalRect());

        // Scroll down advances to page 1, wrap around after page 2
        assertTrue(root.onMouseScroll(40, 40, 0, -1));
        root.layoutIfNeeded();
        assertEquals(1, grid.currentPage());
        assertEquals(7, grid.mountedItemCount());

        grid.nextPage();
        root.layoutIfNeeded();
        assertEquals(2, grid.currentPage());
        assertEquals(6, grid.mountedItemCount());

        // Wrap around to page 0
        grid.nextPage();
        root.layoutIfNeeded();
        assertEquals(0, grid.currentPage());
    }

    @Test
    void tickAndDoubleClickPropagateThroughUIRoot() {
        AtomicInteger visibleTicks = new AtomicInteger();
        AtomicInteger hiddenTicks = new AtomicInteger();
        AtomicBoolean sawDoubleClick = new AtomicBoolean(false);

        UIElement active = new UIElement().size(50, 20)
                .onTick(visibleTicks::incrementAndGet)
                .onClick(click -> {
                    if (click.doubleClick()) {
                        sawDoubleClick.set(true);
                        click.consume();
                    }
                });
        UIElement hidden = new UIElement().size(20, 20)
                .visible(false)
                .onTick(hiddenTicks::incrementAndGet);

        UIRoot root = new UIRoot(ETUI.column(active, hidden));
        root.resize(200, 100);
        root.layoutIfNeeded();

        root.tick();
        root.tick();
        assertEquals(2L, root.tickCount());
        assertEquals(2, visibleTicks.get());
        assertEquals(0, hiddenTicks.get());

        // Single click does not trigger double-click branch
        root.onMouseDown(10, 10, 0, 0, false);
        root.onMouseUp(10, 10, 0, 0);
        assertFalse(sawDoubleClick.get());

        // Double click propagates to MouseClick
        root.onMouseDown(10, 10, 0, 0, true);
        assertTrue(root.onMouseUp(10, 10, 0, 0));
        assertTrue(sawDoubleClick.get());
    }

    @Test
    void richTextAndMultilineWrappingWorkEndToEnd() {
        record FakeComponent(String text) {}

        FakeComponent titleComp = new FakeComponent("Smelting Recipe");
        FakeComponent btnComp = new FakeComponent("Confirm");
        FakeComponent longDesc = new FakeComponent("ABCDEFGHIJKL"); // 12 chars * 6px = 72px

        Label wrappedLabel = ETUI.richLabel(longDesc).wrap(true).lineGap(2);
        wrappedLabel.width(36); // 6 chars per line -> 2 lines

        Button compButton = ETUI.richButton(btnComp);

        WindowFrame frame = ETUI.window(w -> w
                .richTitleTab(titleComp)
                .body(ETUI.column(wrappedLabel, compButton))
        );

        UIRoot root = new UIRoot(frame);
        root.setRichTextSupport(
                obj -> (obj instanceof FakeComponent c ? c.text() : String.valueOf(obj)).length() * 6,
                (obj, maxW) -> {
                    String s = obj instanceof FakeComponent c ? c.text() : String.valueOf(obj);
                    int perLine = Math.max(1, maxW / 6);
                    List<String> lines = new ArrayList<>();
                    for (int i = 0; i < s.length(); i += perLine) {
                        lines.add(s.substring(i, Math.min(s.length(), i + perLine)));
                    }
                    return lines;
                }
        );
        root.resize(300, 200);
        root.layoutIfNeeded();

        assertEquals(2, wrappedLabel.wrappedLines().size());
        // 2 lines * 9px + 2px gap = 20px
        assertEquals(20, wrappedLabel.globalRect().height());
        // "Confirm" = 7 * 6 = 42px + 12px padding = 54px
        assertEquals(54, compButton.globalRect().width());
    }

    @Test
    void sliderScrubWheelAndKeyboardWork() {
        State<Integer> layer = State.of(0);
        Slider slider = ETUI.intSlider(layer, 0, 5)
                .formatInt(v -> v == 0 ? "层数：全部" : "层数：" + v);
        slider.size(108, 16);

        UIRoot root = new UIRoot(ETUI.column(slider));
        root.resize(200, 100);
        root.layoutIfNeeded();

        // Drag to far right -> max (5)
        assertTrue(root.onMouseDown(104, 8, 0));
        assertEquals(5, layer.get());
        assertTrue(root.onMouseUp(104, 8, 0));

        // Wheel down decrements by step (1)
        assertTrue(root.onMouseScroll(50, 8, 0, -1));
        assertEquals(4, layer.get());

        // Left key decrements by step (1) when focused
        assertTrue(root.onKeyDown(263, 0, 0));
        assertEquals(3, layer.get());
    }

    @Test
    void buttonIconCenteringAndPendingDragThresholdWork() {
        xyz.eaker.etlib.ui.widget.IconButton iconBtn = ETUI.iconButton(IDrawable.solid(0xFFFFFFFF)).iconSize(10, 10);
        iconBtn.size(16, 16);

        AtomicInteger clickCount = new AtomicInteger();
        UIElement draggableSlot = new UIElement() {
            @Override
            public void onEvent(IUIEvent event) {
                if (event instanceof IUIEvent.MouseDown down && down.button() == 0 && root != null) {
                    root.startPendingDrag(down.mouseX(), down.mouseY(), 4.0,
                            () -> DragSession.of("iron_ingot", IDrawable.solid(0xFFFFFFFF)));
                    down.consume();
                    return;
                }
                super.onEvent(event);
            }
        }.size(18, 18).onClick(c -> {
            clickCount.incrementAndGet();
            c.consume();
        });

        TextField search = ETUI.textField(State.of("")).borderColor(0xFFFFFF00);

        UIRoot root = new UIRoot(ETUI.row(iconBtn, draggableSlot, search));
        root.resize(200, 50);
        root.layoutIfNeeded();

        // 10x10 icon centered inside 16x16 button -> inset by 3px
        assertEquals(new Rect(3, 3, 10, 10), iconBtn.resolveIconRect());

        // Move < 4px and release -> normal click fires, no drag started
        int sx = draggableSlot.globalRect().x() + 9;
        int sy = draggableSlot.globalRect().y() + 9;
        root.onMouseDown(sx, sy, 0);
        root.onMouseDrag(sx + 2, sy, 2, 0, 0);
        assertNull(root.activeDrag());
        root.onMouseUp(sx + 2, sy, 0);
        assertEquals(1, clickCount.get());

        // Move >= 4px -> promotes to DragSession and suppresses click on release
        root.onMouseDown(sx, sy, 0);
        root.onMouseDrag(sx + 5, sy, 5, 0, 0);
        assertNotNull(root.activeDrag());
        assertEquals("iron_ingot", root.activeDrag().payload());
        root.onMouseUp(sx + 5, sy, 0);
        assertNull(root.activeDrag());
        assertEquals(1, clickCount.get());
    }
}
