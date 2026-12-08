package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.OverlayLayer;
import xyz.eaker.etlib.ui.core.PopoverPlacement;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.ChoicePopover;
import xyz.eaker.etlib.ui.widget.CollapsiblePanel;
import xyz.eaker.etlib.ui.widget.Dialog;
import xyz.eaker.etlib.ui.widget.InlineEditableLabel;
import xyz.eaker.etlib.ui.widget.PlayerInventoryWidget;
import xyz.eaker.etlib.ui.widget.TextField;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.ui.widget.WindowFrame;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WidgetsBatch1Test {

    private static void click(UIRoot root, UIElement el) {
        double x = el.globalRect().x() + el.globalRect().width() / 2.0;
        double y = el.globalRect().y() + el.globalRect().height() / 2.0;
        root.onMouseDown(x, y, 0);
        root.onMouseUp(x, y, 0);
    }

    @Test
    void buttonSelectionSilentNoOpSoundAndAncestorDisabled() {
        AtomicInteger sounds = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        State<Boolean> selected = State.of(true);
        State<Boolean> parentEnabled = State.of(true);

        Button radioBtn = ETUI.button("Mode A")
                .selectedWhen(selected::get)
                .selectionMode(true);
        radioBtn.size(50, 18).onClick(e -> clicks.incrementAndGet());

        UIElement container = ETUI.column(radioBtn).enabledWhen(parentEnabled::get);
        UIRoot root = new UIRoot(container);
        root.setClickSoundPlayer(sounds::incrementAndGet);
        root.resize(200, 100);
        root.layoutIfNeeded();

        // Already selected in selectionMode -> silent no-op (no sound, no callback)
        click(root, radioBtn);
        assertEquals(0, sounds.get());
        assertEquals(0, clicks.get());

        // Unselected -> triggers sound and callback
        selected.set(false);
        click(root, radioBtn);
        assertEquals(1, sounds.get());
        assertEquals(1, clicks.get());

        // Disabling ancestor disables child button
        parentEnabled.set(false);
        assertFalse(radioBtn.isEffectivelyEnabled());
        click(root, radioBtn);
        assertEquals(1, sounds.get());
        assertEquals(1, clicks.get());
    }

    @Test
    void choicePopoverSubmitsNewValueAndClosesSilentlyOnCurrentValue() {
        AtomicInteger sounds = new AtomicInteger();
        AtomicInteger submitCount = new AtomicInteger();
        State<String> current = State.of("MV");

        Button trigger = ETUI.button("Pick");
        trigger.size(40, 18);
        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), trigger));
        root.setClickSoundPlayer(sounds::incrementAndGet);
        root.resize(300, 200);
        root.layoutIfNeeded();

        List<ChoicePopover.Option<String>> options = List.of(
                ChoicePopover.Option.ofText("LV", "LV", "32V"),
                ChoicePopover.Option.ofText("MV", "MV", "128V"),
                ChoicePopover.Option.ofText("HV", "HV", "512V")
        );

        // Open and click already-selected "MV" -> closes silently
        ChoicePopover<String> pop1 = ETUI.choicePopover(options, 3, 24, 18, current::get, v -> {
            current.set(v);
            submitCount.incrementAndGet();
        });
        pop1.openAnchored(root, trigger, PopoverPlacement.BOTTOM);
        root.layoutIfNeeded();
        click(root, pop1.children().get(1)); // MV
        assertEquals(0, sounds.get());
        assertEquals(0, submitCount.get());
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));

        // Open and click "HV" -> plays sound, submits, and closes
        ChoicePopover<String> pop2 = ETUI.choicePopover(options, 3, 24, 18, current::get, v -> {
            current.set(v);
            submitCount.incrementAndGet();
        });
        pop2.openAnchored(root, trigger, PopoverPlacement.BOTTOM);
        root.layoutIfNeeded();
        click(root, pop2.children().get(2)); // HV
        assertEquals(1, sounds.get());
        assertEquals(1, submitCount.get());
        assertEquals("HV", current.get());
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));
    }

    @Test
    void collapsiblePanelExpandsAndUpdatesOccupiedRects() {
        UIElement body = ETUI.column(c -> c.size(80, 40));
        CollapsiblePanel drawer = ETUI.collapsiblePanel("I/O", IDrawable.solid(0xFF39C5BB), body);

        WindowFrame window = ETUI.window(w -> w
                .titleTab("机器")
                .leftAttachment(drawer, 10, 4)
                .body(ETUI.column(c -> c.size(176, 166)))
        );

        UIRoot root = new UIRoot(window);
        root.resize(400, 300);
        root.layoutIfNeeded();

        int collapsedH = drawer.globalRect().height();
        assertFalse(drawer.isExpanded());
        assertFalse(body.isEffectivelyVisible());

        // Click toggle button -> expands automatically via reactive visibleWhen
        click(root, drawer.toggleButton());
        root.layoutIfNeeded();
        assertTrue(drawer.isExpanded());
        assertTrue(body.isEffectivelyVisible());
        assertTrue(drawer.globalRect().height() > collapsedH);

        // occupiedRects includes mainPanel, titleEar, and expanded drawer
        List<Rect> occupied = root.occupiedRects();
        assertTrue(occupied.contains(window.mainPanelRect()));
        assertTrue(occupied.contains(drawer.globalRect()));
    }

    @Test
    void dialogEscOrderRespectsNestedPopoverAndRestoresFocus() {
        State<String> text = State.of("abc");
        TextField baseField = ETUI.textField(text);
        baseField.size(80, 16);

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), baseField));
        root.resize(300, 200);
        root.layoutIfNeeded();

        // Focus baseField before opening dialog
        root.setFocused(baseField);
        assertEquals(baseField, root.focusedElement());

        Button innerBtn = ETUI.button("Menu");
        innerBtn.size(40, 18);
        Dialog dialog = ETUI.dialog("附件配置", innerBtn);
        dialog.openIn(root);
        root.layoutIfNeeded();

        // Open a popover on top of dialog
        UIElement pop = ETUI.column(c -> c.size(50, 30));
        root.openPopover(innerBtn, PopoverPlacement.BOTTOM, pop);
        root.layoutIfNeeded();
        assertEquals(2, root.overlays().entries(OverlayLayer.POPOVER).size());

        // First ESC closes ONLY the top-most popover; dialog remains open
        assertTrue(root.onKeyDown(256, 0, 0));
        assertEquals(1, root.overlays().entries(OverlayLayer.POPOVER).size());

        // Second ESC closes dialog and restores focus to baseField
        assertTrue(root.onKeyDown(256, 0, 0));
        assertEquals(0, root.overlays().entries(OverlayLayer.POPOVER).size());
        assertEquals(baseField, root.focusedElement());
    }

    @Test
    void inlineEditableLabelCommitsOnEnterAndRestoresOnEsc() {
        State<String> name = State.of("频道1");
        AtomicReference<String> committed = new AtomicReference<>();
        InlineEditableLabel editable = ETUI.inlineEditableLabel(name).onCommit(committed::set);

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), editable));
        root.resize(300, 100);
        root.layoutIfNeeded();

        assertFalse(editable.isEditing());
        assertTrue(editable.displayLabel().isVisible());
        assertFalse(editable.inputField().isVisible());

        // Click label -> enters inline editing mode
        click(root, editable.displayLabel());
        root.layoutIfNeeded();
        assertTrue(editable.isEditing());
        assertEquals(editable.inputField(), root.focusedElement());

        // Type 'A' and press Enter -> commits
        root.onCharTyped('A', 0);
        root.onKeyDown(257, 0, 0);
        root.layoutIfNeeded();
        assertFalse(editable.isEditing());
        assertEquals("频道1A", name.get());
        assertEquals("频道1A", committed.get());

        // Enter edit again, type 'X', press ESC -> cancels & restores
        click(root, editable.displayLabel());
        root.layoutIfNeeded();
        root.onCharTyped('X', 0);
        root.onKeyDown(256, 0, 0);
        root.layoutIfNeeded();
        assertFalse(editable.isEditing());
        assertEquals("频道1A", name.get());
    }

    @Test
    void playerInventoryWidgetAndDisabledScrollBarBehaveCorrectly() {
        PlayerInventoryWidget inv = ETUI.playerInventory();
        var smallContent = ETUI.column(c -> c.size(50, 20));
        var scrollView = ETUI.scrollView(sv -> sv.size(50, 60), smallContent); // cannot scroll
        var scrollBar = ETUI.scrollBar(scrollView);
        scrollBar.size(12, 60);

        UIRoot root = new UIRoot(ETUI.row(r -> r.gap(4), inv, scrollView, scrollBar));
        root.resize(300, 200);
        root.layoutIfNeeded();

        assertEquals(162, inv.measuredSize().width());
        assertEquals(76, inv.measuredSize().height()); // 54 + 4 + 18

        assertFalse(scrollView.canScroll());
        assertFalse(scrollBar.isEffectivelyEnabled());
        // Dragging disabled scrollbar does not change progress
        double sx = scrollBar.globalRect().x() + 6;
        double sy = scrollBar.globalRect().y() + 30;
        root.onMouseDown(sx, sy, 0);
        assertEquals(0f, scrollBar.progressState().get(), 0.001f);
    }

    @Test
    void cursorChangesByWidgetAndScrollBarUsesVanilla14pxTrack() {
        Button activeBtn = ETUI.button("Go");
        activeBtn.size(30, 18);
        Button disabledBtn = ETUI.button("No").enabled(false);
        disabledBtn.size(30, 18);
        TextField field = ETUI.textField(State.of(""));
        field.size(50, 16);

        var scrollView = ETUI.scrollView(sv -> sv.size(40, 40), ETUI.column(c -> c.size(40, 120)));
        var scrollBar = ETUI.scrollBar(scrollView);
        scrollBar.height(40);

        UIRoot root = new UIRoot(ETUI.row(r -> r.gap(4).padding(5), activeBtn, disabledBtn, field, scrollView, scrollBar));
        root.resize(300, 100);
        root.layoutIfNeeded();

        // Default ScrollBar width is 14px (1px border + 12px vanilla scroller + 1px border)
        assertEquals(14, scrollBar.measuredSize().width());

        // Hover active button -> POINTER
        root.onMouseMove(activeBtn.globalRect().x() + 5, activeBtn.globalRect().y() + 5);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.POINTER, root.activeCursor());

        // Hover disabled button -> NOT_ALLOWED
        root.onMouseMove(disabledBtn.globalRect().x() + 5, disabledBtn.globalRect().y() + 5);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.NOT_ALLOWED, root.activeCursor());

        // Hover TextField -> IBEAM
        root.onMouseMove(field.globalRect().x() + 5, field.globalRect().y() + 5);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.IBEAM, root.activeCursor());

        // Hover active ScrollBar -> POINTER; dragging ScrollBar -> RESIZE_NS
        double sbx = scrollBar.globalRect().x() + 7;
        double sby = scrollBar.globalRect().y() + 10;
        root.onMouseMove(sbx, sby);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.POINTER, root.activeCursor());
        root.onMouseDown(sbx, sby, 0);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.RESIZE_NS, root.activeCursor());
        root.onMouseUp(sbx, sby, 0);

        // Hover empty space -> DEFAULT
        root.onMouseMove(290, 90);
        assertEquals(xyz.eaker.etlib.ui.core.UICursor.DEFAULT, root.activeCursor());
    }

    @Test
    void selfDrawnTextFieldSupportsCaretSelectionWordJumpClipboardAndMouseDrag() {
        State<String> value = State.of("hello world");
        AtomicReference<String> clipboard = new AtomicReference<>("");

        TextField field = ETUI.textField(value);
        field.size(120, 16);

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), field));
        root.setClipboard(clipboard::get, clipboard::set);
        root.resize(200, 100);
        root.layoutIfNeeded();

        // Click near index 5 (after "hello"): innerX = 14, 5 chars * 6px = 30 -> x = 44
        double baseX = field.globalRect().x() + 4;
        double midY = field.globalRect().y() + 8;
        root.onMouseDown(baseX + 30, midY, 0);
        root.onMouseUp(baseX + 30, midY, 0);
        assertEquals(field, root.focusedElement());
        assertEquals(5, field.cursorPos());

        // Type '!' at caret -> "hello! world"
        root.onCharTyped('!', 0);
        assertEquals("hello! world", value.get());
        assertEquals(6, field.cursorPos());

        // Home + Shift+Right x5 -> selects "hello"
        root.onKeyDown(268, 0, 0); // Home
        assertEquals(0, field.cursorPos());
        for (int i = 0; i < 5; i++) {
            root.onKeyDown(262, 0, 1); // Shift+Right
        }
        assertTrue(field.hasSelection());
        assertEquals("hello", field.selectedText());

        // Ctrl+C copies selection, End + Ctrl+V pastes at end
        root.onKeyDown(67, 0, 2); // Ctrl+C
        assertEquals("hello", clipboard.get());
        root.onKeyDown(269, 0, 0); // End
        root.onKeyDown(86, 0, 2); // Ctrl+V
        assertEquals("hello! worldhello", value.get());

        // Cmd+A (macOS Super=8) + Cmd+X cuts entire text
        root.onKeyDown(65, 0, 8);
        assertEquals("hello! worldhello", field.selectedText());
        root.onKeyDown(88, 0, 8);
        assertEquals("", value.get());
        assertEquals("hello! worldhello", clipboard.get());

        // Paste back, mouse drag select first 6 chars ("hello!"), Delete removes selection
        root.onKeyDown(86, 0, 8);
        root.onMouseDown(baseX, midY, 0);
        root.onMouseDrag(baseX + 36, midY, 36, 0, 0);
        root.onMouseUp(baseX + 36, midY, 0);
        assertEquals("hello!", field.selectedText());
        root.onKeyDown(261, 0, 0); // Delete
        assertEquals(" worldhello", value.get());
    }
}
