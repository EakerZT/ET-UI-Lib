package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Extensible custom-paint widget with full {@link IUIEvent} and lifecycle support.
 *
 * <p>Designed for specialized rendering that sits outside standard widgets (e.g. 3D multiblock
 * structure viewers, entity/block previews, custom recipe animations, or interactive graphs),
 * while still participating fully in layout, clipping, tooltips, tick updates, and event bubbling.
 */
public class CustomCanvas extends UIElement {

    @FunctionalInterface
    public interface IRenderer {
        void render(IUICanvas canvas, Rect rect, double mouseX, double mouseY, boolean hovered);
    }

    private IRenderer renderer;
    private Function<Constraints, Size> measurer;
    private boolean clipToBounds = false;

    private Consumer<IUIEvent.MouseDown> onMouseDown;
    private Consumer<IUIEvent.MouseUp> onMouseUp;
    private Consumer<IUIEvent> onAnyEvent;

    public CustomCanvas() {
        hitTestable(true);
    }

    public CustomCanvas(IDrawable painter) {
        this();
        painter(painter);
    }

    public CustomCanvas(IRenderer renderer) {
        this();
        this.renderer = renderer;
    }

    public CustomCanvas painter(IDrawable painter) {
        this.renderer = painter != null ? (canvas, rect, mx, my, hovered) -> painter.draw(canvas, rect) : null;
        return this;
    }

    public CustomCanvas renderer(IRenderer renderer) {
        this.renderer = renderer;
        return this;
    }

    public CustomCanvas measurer(Function<Constraints, Size> measurer) {
        this.measurer = measurer;
        markLayoutDirty();
        return this;
    }

    public CustomCanvas clipToBounds(boolean clip) {
        this.clipToBounds = clip;
        return this;
    }

    public CustomCanvas onMouseDown(Consumer<IUIEvent.MouseDown> handler) {
        this.onMouseDown = handler;
        return this;
    }

    public CustomCanvas onMouseUp(Consumer<IUIEvent.MouseUp> handler) {
        this.onMouseUp = handler;
        return this;
    }

    public CustomCanvas onAnyEvent(Consumer<IUIEvent> handler) {
        this.onAnyEvent = handler;
        return this;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        if (measurer != null) {
            Size s = measurer.apply(constraints);
            if (s != null) {
                return s;
            }
        }
        return super.onMeasure(constraints);
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        if (renderer == null) return;
        double mx = root != null ? root.lastMouseX() : -1;
        double my = root != null ? root.lastMouseY() : -1;
        boolean hovered = root != null && root.hoveredElement() == this;

        if (clipToBounds) {
            canvas.pushScissor(globalRect);
        }
        try {
            renderer.render(canvas, globalRect, mx, my, hovered);
        } finally {
            if (clipToBounds) {
                canvas.popScissor();
            }
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (onAnyEvent != null) {
            onAnyEvent.accept(event);
            if (event.isConsumed()) {
                return;
            }
        }
        switch (event) {
            case IUIEvent.MouseDown down -> {
                if (onMouseDown != null) onMouseDown.accept(down);
            }
            case IUIEvent.MouseUp up -> {
                if (onMouseUp != null) onMouseUp.accept(up);
            }
            default -> super.onEvent(event);
        }
    }
}
