package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.DragSession;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.widget.Button;
import xyz.eaker.etlib.ui.widget.GhostItemSlot;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JivInfrastructureTest {

    @Test
    void globalHotkeysAndMouseModifiersWorkWithoutFocus() {
        AtomicBoolean shiftClicked = new AtomicBoolean(false);
        AtomicInteger rPressed = new AtomicInteger();

        Button btn = ETUI.button("Fill");
        btn.size(40, 18).onClick(e -> shiftClicked.set(e.isShiftDown()));

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), btn));
        root.addGlobalKeyListener(k -> {
            if (k.keyCode() == 82) { // 'R'
                rPressed.incrementAndGet();
                return true;
            }
            return false;
        });

        root.resize(200, 100);
        root.layoutIfNeeded();

        // No element is focused, yet global hotkey 'R' fires
        assertNull(root.focusedElement());
        assertTrue(root.onKeyDown(82, 0, 0));
        assertEquals(1, rPressed.get());

        // Shift+Click propagates MOD_SHIFT to MouseClick
        double cx = btn.globalRect().x() + 10;
        double cy = btn.globalRect().y() + 9;
        root.onMouseDown(cx, cy, 0, IUIEvent.MOD_SHIFT);
        root.onMouseUp(cx, cy, 0, IUIEvent.MOD_SHIFT);
        assertTrue(shiftClicked.get());
    }

    @Test
    void crossRootDragSessionHighlightsTargetsAcceptsDropAndCancelsOnEsc() {
        State<String> filter = State.of(null);
        GhostItemSlot<String> hostTarget = ETUI.ghostItemSlot(filter::get, filter::set);
        UIRoot hostRoot = new UIRoot(ETUI.column(c -> c.padding(20), hostTarget));
        hostRoot.resize(200, 100);
        hostRoot.layoutIfNeeded();

        UIRoot overlayRoot = new UIRoot(ETUI.column());
        overlayRoot.setExternalDropTargetsSupplier(hostRoot::ghostDropTargets);
        overlayRoot.resize(200, 100);
        overlayRoot.layoutIfNeeded();

        AtomicBoolean completed = new AtomicBoolean(false);
        AtomicBoolean canceled = new AtomicBoolean(false);
        AtomicInteger previewDraws = new AtomicInteger();
        AtomicInteger highlightDraws = new AtomicInteger();

        overlayRoot.startDrag(new DragSession(
                "diamond",
                (c, r) -> previewDraws.incrementAndGet(),
                16, 16,
                DragSession.DEFAULT_TARGET_HIGHLIGHT,
                () -> completed.set(true),
                () -> canceled.set(true)
        ));

        IUICanvas spyCanvas = new IUICanvas() {
            @Override public void fillRect(int x, int y, int width, int height, int argb) {
                if (argb == DragSession.DEFAULT_TARGET_HIGHLIGHT) {
                    highlightDraws.incrementAndGet();
                }
            }
            @Override public void drawBorder(int x, int y, int width, int height, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
        };

        overlayRoot.renderOverlays(spyCanvas);
        assertEquals(1, highlightDraws.get(), "Accepting host IGhostDropTarget must be highlighted");
        assertEquals(1, previewDraws.get(), "Drag preview must render at cursor");

        // Release mouse directly over hostTarget -> accepts drop across roots
        double tx = hostTarget.globalRect().x() + 9;
        double ty = hostTarget.globalRect().y() + 9;
        assertTrue(overlayRoot.onMouseUp(tx, ty, 0));
        assertNull(overlayRoot.activeDrag());
        assertTrue(completed.get());
        assertFalse(canceled.get());
        assertEquals("diamond", filter.get());

        // Starting another drag and pressing ESC cancels it
        AtomicBoolean escCanceled = new AtomicBoolean(false);
        overlayRoot.startDrag(new DragSession("gold", IDrawable.solid(0xFFFFD700), 16, 16,
                DragSession.DEFAULT_TARGET_HIGHLIGHT, null, () -> escCanceled.set(true)));
        assertTrue(overlayRoot.onKeyDown(256, 0, 0));
        assertNull(overlayRoot.activeDrag());
        assertTrue(escCanceled.get());
    }

    @Test
    void nativeRichTooltipDelegationWorksOnCanvas() {
        AtomicReference<List<?>> capturedLines = new AtomicReference<>();
        AtomicReference<Object> capturedItem = new AtomicReference<>();

        Button btn = ETUI.button("Item");
        btn.size(30, 18)
                .richTooltip(() -> List.of("Iron Ingot", "Fe"))
                .tooltipItemContext(() -> "MockItemStack");

        UIRoot root = new UIRoot(ETUI.column(c -> c.padding(10), btn));
        root.resize(200, 100);
        root.layoutIfNeeded();
        root.onMouseMove(btn.globalRect().x() + 5, btn.globalRect().y() + 5);

        IUICanvas nativeCanvas = new IUICanvas() {
            @Override public void fillRect(int x, int y, int width, int height, int argb) {}
            @Override public void drawBorder(int x, int y, int width, int height, int argb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
            @Override public boolean drawNativeTooltip(List<?> lines, Object image, Object itemContext, int mouseX, int mouseY) {
                capturedLines.set(lines);
                capturedItem.set(itemContext);
                return true;
            }
        };

        root.renderOverlays(nativeCanvas);
        assertEquals(List.of("Iron Ingot", "Fe"), capturedLines.get());
        assertEquals("MockItemStack", capturedItem.get());
    }
}
