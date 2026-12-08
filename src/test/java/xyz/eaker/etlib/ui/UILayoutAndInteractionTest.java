package xyz.eaker.etlib.ui;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.OverlayLayer;
import xyz.eaker.etlib.ui.core.PopoverPlacement;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.DynamicTabController;
import xyz.eaker.etlib.ui.widget.TabEntry;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.ui.widget.WindowFrame;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class UILayoutAndInteractionTest {

    @Test
    void togglingRightScrollEarDoesNotShiftMainPanelCentering() {
        State<Integer> totalRows = State.of(4); // <= 6 rows: scroll ear hidden
        State<Float> scrollProgress = State.of(0f);

        UIElement scrollEar = ETUI.scrollBarEar(scrollProgress, 6 * 18)
                .id("scroll_ear")
                .visibleWhen(() -> totalRows.get() > 6);

        WindowFrame window = ETUI.window(w -> w
                .titleTab("终端面板")
                .rightAttachment(scrollEar, 24)
                .body(ETUI.column(c -> c.padding(7).size(176, 220)))
        );

        UIRoot root = new UIRoot(window);
        root.resize(427, 240);
        root.layoutIfNeeded();

        Rect rectWithoutScroll = window.mainPanelRect();
        assertFalse(scrollEar.isVisible());
        assertEquals(Rect.ZERO, scrollEar.globalRect());

        // Exceed 1 page -> scroll ear becomes visible automatically via reactive visibleWhen (no manual markLayoutDirty!)
        totalRows.set(10);
        root.layoutIfNeeded();

        Rect rectWithScroll = window.mainPanelRect();
        assertTrue(scrollEar.isVisible());
        assertEquals(rectWithoutScroll, rectWithScroll, "Main panel must stay centered without jumping");
        assertTrue(scrollEar.globalRect().x() >= rectWithScroll.right() - 4);

        // Protruding scroll ear outside mainPanel must still receive hitTest
        double mx = scrollEar.globalRect().x() + scrollEar.globalRect().width() / 2.0;
        double my = scrollEar.globalRect().y() + scrollEar.globalRect().height() / 2.0;
        assertNotNull(root.hitTest(mx, my));
    }

    @Test
    void dynamicTabsSupportAddRemoveAndActiveFallback() {
        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("meter_1", "Meter 1", IDrawable.solid(0xFF888888), () -> ETUI.label("Page 1").id("page_1")),
                new TabEntry("meter_2", "Meter 2", IDrawable.solid(0xFF999999), () -> ETUI.label("Page 2").id("page_2")),
                new TabEntry("hatch", "Energy Hatch", IDrawable.solid(0xFF333333), () -> ETUI.label("128 V (MV)").id("page_hatch"))
        );

        tabs.select("hatch");
        assertEquals("hatch", tabs.activeTabId().get());

        // Removing an earlier tab must NOT shift activeTabId
        assertTrue(tabs.removeTab("meter_1"));
        assertEquals("hatch", tabs.activeTabId().get());

        // Removing the active tab falls back cleanly to an existing tab
        assertTrue(tabs.removeTab("hatch"));
        assertEquals("meter_2", tabs.activeTabId().get());

        // Dynamically adding a new tab works at runtime
        tabs.addTab(new TabEntry("cover_fluid", "Fluid Filter", IDrawable.solid(0xFF00AAFF), () -> ETUI.label("Filter")));
        assertEquals(2, tabs.tabs().size());
        tabs.select("cover_fluid");
        assertEquals("cover_fluid", tabs.activeTabId().get());
    }

    @Test
    void popoverOccludesUnderlyingButtonAndDismissesOnOutsideClick() {
        AtomicInteger underClicks = new AtomicInteger();
        AtomicInteger popoverClicks = new AtomicInteger();
        AtomicBoolean dismissed = new AtomicBoolean(false);

        Button underBtn = ETUI.button("电压");
        underBtn.id("under_btn").size(40, 20).onClick(e -> underClicks.incrementAndGet());

        WindowFrame window = ETUI.window(w -> w
                .titleTab("调试能源仓")
                .body(ETUI.column(c -> c.alignCross(Align.START).padding(10).size(160, 120), underBtn))
        );

        UIRoot root = new UIRoot(window);
        root.resize(400, 300);
        root.layoutIfNeeded();

        // Open a Popover anchored directly over/beside the button
        Button popBtn = ETUI.button("MV (128V)");
        popBtn.id("pop_btn").size(60, 20).onClick(e -> popoverClicks.incrementAndGet());
        UIElement popoverPanel = ETUI.column(c -> c.padding(4).background(IDrawable.standardPanel()), popBtn);

        // Anchor with negative offset so popover overlaps underBtn to test occlusion
        root.openPopover(underBtn::globalRect, PopoverPlacement.BOTTOM, -20, popoverPanel, () -> dismissed.set(true));
        root.layoutIfNeeded();

        // Click inside overlapping area -> must hit popBtn, NOT underBtn
        double cx = popBtn.globalRect().x() + 5;
        double cy = popBtn.globalRect().y() + 5;
        assertEquals(popBtn, root.hitTest(cx, cy));
        root.onMouseDown(cx, cy, 0);
        root.onMouseUp(cx, cy, 0);

        assertEquals(1, popoverClicks.get());
        assertEquals(0, underClicks.get());
        assertTrue(root.overlays().hasOverlays(OverlayLayer.POPOVER));

        // Click outside popover -> dismisses popover
        root.onMouseDown(2, 2, 0);
        assertTrue(dismissed.get());
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));
    }

    @Test
    void scrollBarDragAndBidirectionalScrollViewBinding() {
        var scrollView = ETUI.scrollView(
                sv -> sv.scrollStep(10).size(100, 50),
                ETUI.column(c -> c.size(100, 150)) // maxScroll = 100
        );
        var scrollBar = ETUI.scrollBar(scrollView);
        scrollBar.size(12, 50).id("sb");

        var root = new UIRoot(ETUI.row(r -> r.gap(4), scrollView, scrollBar));
        root.resize(200, 100);
        root.layoutIfNeeded();

        assertTrue(scrollView.canScroll());
        assertEquals(100, scrollView.maxScroll());

        // Mouse wheel down on ScrollView -> updates ScrollBar progress
        double svX = scrollView.globalRect().x() + 10;
        double svY = scrollView.globalRect().y() + 10;
        assertTrue(root.onMouseScroll(svX, svY, 0, -2.0)); // +20px => 0.2 progress
        assertEquals(20f, scrollView.scrollOffsetState().get(), 0.01f);
        assertEquals(0.2f, scrollBar.progressState().get(), 0.01f);

        // Press & drag ScrollBar thumb even when cursor moves horizontally outside track
        double sbX = scrollBar.globalRect().x() + 6;
        double sbTop = scrollBar.globalRect().y();
        assertTrue(root.onMouseDown(sbX, sbTop + 5, 0));
        assertTrue(root.onMouseDrag(sbX + 40, sbTop + 50, 40, 45, 0));
        root.onMouseUp(sbX + 40, sbTop + 50, 0);

        assertEquals(1.0f, scrollBar.progressState().get(), 0.01f);
        assertEquals(100f, scrollView.scrollOffsetState().get(), 0.5f);
    }

    @Test
    void popoverAutoFlipsAtViewportEdgeAndEscCloses() {
        UIElement anchorNearBottom = new UIElement().size(40, 20);
        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(new xyz.eaker.etlib.ui.core.Insets(10, 170, 0, 0)), anchorNearBottom));
        root.resize(200, 200);
        root.layoutIfNeeded();

        UIElement popup = new UIElement().size(60, 40);
        root.openPopover(anchorNearBottom, PopoverPlacement.BOTTOM, popup);
        root.layoutIfNeeded();

        // Since anchor bottom is 190 and screenH is 200, 40px popup cannot fit below -> flips ABOVE anchor
        assertTrue(popup.globalRect().bottom() <= anchorNearBottom.globalRect().y(),
                "Popover should flip above anchor near bottom viewport edge");

        // ESC closes popover
        assertTrue(root.onKeyDown(256, 0, 0));
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));
    }

    @Test
    void modalBlocksUnderlyingClicks() {
        AtomicInteger underClicks = new AtomicInteger();
        Button underBtn = ETUI.button("Behind");
        underBtn.size(50, 20).onClick(e -> underClicks.incrementAndGet());

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(5), underBtn));
        root.resize(300, 200);
        root.layoutIfNeeded();

        UIElement dialog = new UIElement().size(80, 40);
        root.openModal(dialog, null);
        root.layoutIfNeeded();

        // Click directly on underlying button outside modal bounds -> must be blocked
        double bx = underBtn.globalRect().x() + 5;
        double by = underBtn.globalRect().y() + 5;
        assertNull(root.hitTest(bx, by));
        root.onMouseDown(bx, by, 0);
        root.onMouseUp(bx, by, 0);
        assertEquals(0, underClicks.get());
    }

    @Test
    void textFieldTypingValidationSubmitRightClickClearAndEscBlur() {
        State<String> value = State.of("");
        var submitted = new java.util.concurrent.atomic.AtomicReference<String>();
        var field = ETUI.textField(value).numericOnly().placeholder("Amps").onSubmit(submitted::set);
        field.size(80, 16);

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), field));
        root.resize(200, 100);
        root.layoutIfNeeded();

        double fx = field.globalRect().x() + 5;
        double fy = field.globalRect().y() + 5;
        root.onMouseDown(fx, fy, 0);
        assertEquals(field, root.focusedElement());

        root.onCharTyped('1', 0);
        root.onCharTyped('a', 0); // rejected by numericOnly
        root.onCharTyped('6', 0);
        assertEquals("16", value.get());

        // Enter submits
        assertTrue(root.onKeyDown(257, 0, 0));
        assertEquals("16", submitted.get());

        // Backspace deletes last char
        assertTrue(root.onKeyDown(259, 0, 0));
        assertEquals("1", value.get());

        // Right-click clears
        root.onMouseDown(fx, fy, 1);
        assertEquals("", value.get());

        // ESC blurs focused TextField
        assertTrue(root.onKeyDown(256, 0, 0));
        assertNull(root.focusedElement());
    }

    @Test
    void tabTooltipsCustomTextMetricsAndWidgetStates() {
        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("hatch", "Energy Hatch", IDrawable.solid(0xFF333333), () -> ETUI.label("调试能源仓").id("title_lbl"))
        );

        AtomicBoolean disabledClicks = new AtomicBoolean(false);
        State<Boolean> toggleState = State.of(false);
        Button disabledBtn = ETUI.button("Off").enabled(false);
        disabledBtn.onClick(e -> disabledClicks.set(true));
        Button toggleBtn = ETUI.button("Filter").selectedWhen(toggleState::get);
        toggleBtn.onClick(e -> toggleState.update(v -> !v));
        var bar = ETUI.progressBar(State.of(1.5f));
        bar.size(50, 10);

        WindowFrame window = ETUI.window(w -> w
                .titleTab("终端面板")
                .topRightTabs(tabs)
                .body(ETUI.column(c -> c.gap(4).padding(8).size(180, 120),
                        ETUI.tabContent(tabs),
                        ETUI.row(r -> r.alignCross(Align.STRETCH).gap(4).height(24), disabledBtn, toggleBtn, bar)
                ))
        );

        UIRoot root = new UIRoot(window);
        // Simulate wider CJK font metrics (10px per char)
        root.setTextMeasurer(s -> s.length() * 10, 10);
        root.resize(400, 300);
        root.layoutIfNeeded();

        UIElement lbl = window.findById("title_lbl");
        assertNotNull(lbl);
        assertEquals(50, lbl.measuredSize().width()); // 5 CJK chars * 10px
        assertEquals(10, lbl.measuredSize().height());

        // Row Align.STRETCH stretches non-fixed-height or constrained children; ProgressBar clamps >1.0 to 1.0
        assertEquals(1.0f, bar.currentProgress(), 0.001f);

        // Disabled button ignores clicks
        double dx = disabledBtn.globalRect().x() + 4;
        double dy = disabledBtn.globalRect().y() + 4;
        root.onMouseDown(dx, dy, 0);
        root.onMouseUp(dx, dy, 0);
        assertFalse(disabledClicks.get());

        // Toggle button flips selected state on click
        double tx = toggleBtn.globalRect().x() + 4;
        double ty = toggleBtn.globalRect().y() + 4;
        root.onMouseDown(tx, ty, 0);
        root.onMouseUp(tx, ty, 0);
        assertTrue(toggleBtn.isSelected());

        // Hovering top-right tab exposes TabEntry.tooltip()
        Rect panel = window.mainPanelRect();
        root.onMouseMove(panel.right() - 10, panel.y() - 10);
        assertEquals(java.util.List.of("Energy Hatch"), root.activeHoverTooltip());
    }

    @Test
    void popoverDimsBackgroundSwallowsDismissClickAndRespectsTheme() {
        AtomicInteger outsideBtnClicks = new AtomicInteger();
        Button outsideBtn = ETUI.button("Outside");
        outsideBtn.size(60, 20).onClick(e -> outsideBtnClicks.incrementAndGet());

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), outsideBtn));
        root.setTheme(xyz.eaker.etlib.ui.render.UITheme.ENDLESS_TECH);
        root.resize(300, 200);
        root.layoutIfNeeded();

        UIElement popup = new UIElement().size(50, 30);
        root.openPopover(() -> new Rect(200, 100, 20, 20), PopoverPlacement.BOTTOM, 2, popup, null);
        root.layoutIfNeeded();

        // Capture fillRect calls during renderOverlays
        var backdropColors = new java.util.ArrayList<Integer>();
        xyz.eaker.etlib.ui.render.IUICanvas spyCanvas = new xyz.eaker.etlib.ui.render.IUICanvas() {
            @Override public xyz.eaker.etlib.ui.render.UITheme theme() { return root.theme(); }
            @Override public void fillRect(int x, int y, int w, int h, int argb) {
                if (x == 0 && y == 0 && w == 300 && h == 200) {
                    backdropColors.add(argb);
                }
            }
            @Override public void drawBorder(int x, int y, int w, int h, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
        };

        root.renderOverlays(spyCanvas);
        assertEquals(
                java.util.List.of(xyz.eaker.etlib.ui.render.UITheme.ENDLESS_TECH.popoverBackdrop()),
                backdropColors,
                "Popover must dim the full screen using the active UITheme popoverBackdrop color"
        );

        // Hovering outsideBtn while dimmed popover is open must be blocked
        double bx = outsideBtn.globalRect().x() + 5;
        double by = outsideBtn.globalRect().y() + 5;
        assertNull(root.hitTest(bx, by));

        // Clicking outsideBtn dismisses the popover AND swallows the click (does not trigger outsideBtn)
        assertTrue(root.onMouseDown(bx, by, 0));
        root.onMouseUp(bx, by, 0);
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));
        assertEquals(0, outsideBtnClicks.get());
    }
}
