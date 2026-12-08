package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.OverlayLayer;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.widget.Checkbox;
import xyz.eaker.etlib.ui.widget.ColorPicker;
import xyz.eaker.etlib.ui.widget.Dropdown;
import xyz.eaker.etlib.ui.widget.RangeSlider;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for config-screen widgets: Checkbox, Dropdown, RangeSlider, ColorPicker, and KeyUp dispatch.
 */
class ConfigWidgetsTest {

    @Test
    void checkboxTogglesOnClickAndSpaceKey() {
        State<Boolean> enabled = State.of(false);
        Checkbox cb = ETUI.checkbox(enabled, "Enable Feature");

        UIRoot root = new UIRoot(ETUI.column(cb));
        root.resize(200, 100);
        root.layoutIfNeeded();

        assertFalse(cb.isChecked());

        // Click toggles true & focuses
        root.onMouseDown(8, 8, 0);
        assertTrue(root.onMouseUp(8, 8, 0));
        assertTrue(enabled.get());
        assertSame(cb, root.focusedElement());

        // Space key toggles false
        assertTrue(root.onKeyDown(32, 0, 0));
        assertFalse(enabled.get());
    }

    @Test
    void dropdownOpensPopoverSelectsOptionAndCloses() {
        State<String> mode = State.of("LEFT");
        Dropdown<String> dd = ETUI.dropdown(mode, List.of("LEFT", "CENTER", "RIGHT"));

        UIRoot root = new UIRoot(ETUI.column(dd));
        root.resize(300, 200);
        root.layoutIfNeeded();

        assertFalse(dd.isOpen());

        // Click dropdown opens popover
        root.onMouseDown(20, 8, 0);
        assertTrue(root.onMouseUp(20, 8, 0));
        assertTrue(dd.isOpen());
        assertTrue(root.overlays().hasOverlays(OverlayLayer.POPOVER));

        root.layoutIfNeeded();
        // Click 3rd option ("RIGHT"): popup top = 18 + 1 = 19, padding = 2 -> row0: 21..37, row1: 38..54, row2: 55..71
        root.onMouseDown(20, 62, 0);
        assertTrue(root.onMouseUp(20, 62, 0));

        assertEquals("RIGHT", mode.get());
        assertFalse(dd.isOpen());
        assertFalse(root.overlays().hasOverlays(OverlayLayer.POPOVER));
    }

    @Test
    void rangeSliderMovesCloserHandleAndMaintainsOrder() {
        State<Integer> low = State.of(2);
        State<Integer> high = State.of(8);
        RangeSlider rs = ETUI.intRangeSlider(low, high, 0, 10, 1);
        rs.size(108, 16);

        UIRoot root = new UIRoot(ETUI.column(rs));
        root.resize(200, 100);
        root.layoutIfNeeded();

        // Click near left -> moves low handle to 0
        assertTrue(root.onMouseDown(4, 8, 0));
        assertEquals(0, low.get());
        assertEquals(8, high.get());
        assertTrue(root.onMouseUp(4, 8, 0));

        // Click near right -> moves high handle to 10
        assertTrue(root.onMouseDown(104, 8, 0));
        assertEquals(0, low.get());
        assertEquals(10, high.get());
        assertTrue(root.onMouseUp(104, 8, 0));

        // Attempting to drag low past high clamps low <= high
        rs.setRange(9, 4);
        assertTrue(low.get() <= high.get());
    }

    @Test
    void colorPickerOpensPopoverAndHsvRoundTripsAccurately() {
        int teal = 0xFF39C5BB;
        float[] hsv = ColorPicker.rgbToHsv((teal >> 16) & 0xFF, (teal >> 8) & 0xFF, teal & 0xFF);
        int back = ColorPicker.hsvToRgb(hsv[0], hsv[1], hsv[2]);
        assertEquals(teal, back);
        assertEquals("#39C5BB", ColorPicker.formatHex(teal, false));

        State<Integer> color = State.of(0x39C5BB);
        ColorPicker picker = ETUI.colorPicker(color);
        UIRoot root = new UIRoot(ETUI.column(picker));
        root.resize(300, 200);
        root.layoutIfNeeded();

        // Click opens HSV popover
        root.onMouseDown(10, 8, 0);
        assertTrue(root.onMouseUp(10, 8, 0));
        assertTrue(picker.isOpen());
        assertTrue(root.overlays().hasOverlays(OverlayLayer.POPOVER));

        // ESC closes popover
        assertTrue(root.onKeyDown(256, 0, 0));
        assertFalse(picker.isOpen());
    }

    @Test
    void keyUpDispatchesToFocusedAndGlobalListeners() {
        AtomicInteger elementKeyUps = new AtomicInteger();
        AtomicInteger globalKeyUps = new AtomicInteger();

        UIElement focusTarget = new UIElement()
                .focusable(true)
                .size(40, 20)
                .onKeyUp(e -> {
                    elementKeyUps.incrementAndGet();
                    if (e.keyCode() == 65) {
                        e.consume();
                    }
                });

        UIRoot root = new UIRoot(ETUI.column(focusTarget));
        root.addGlobalKeyUpListener(e -> {
            globalKeyUps.incrementAndGet();
            return true;
        });
        root.resize(200, 100);
        root.layoutIfNeeded();
        root.setFocused(focusTarget);

        // Key 65 consumed by focused element -> global listener not called
        assertTrue(root.onKeyUp(65, 0, 0));
        assertEquals(1, elementKeyUps.get());
        assertEquals(0, globalKeyUps.get());

        // Key 66 not consumed by focused element -> falls through to global listener
        assertTrue(root.onKeyUp(66, 0, 0));
        assertEquals(2, elementKeyUps.get());
        assertEquals(1, globalKeyUps.get());
    }
}
