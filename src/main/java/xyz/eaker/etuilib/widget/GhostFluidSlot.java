package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.IGhostDropTarget;
import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.UICursor;
import xyz.eaker.etuilib.core.IUIEvent;
import xyz.eaker.etuilib.render.IDrawable;
import xyz.eaker.etuilib.render.IUICanvas;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Non-consuming ghost fluid filter/sample slot.
 * Extracts a fluid sample from a carried fluid container on left-click, rejects non-fluid items,
 * clears on empty-hand click or right-click, and implements {@link IGhostDropTarget} for JIV.
 */
public class GhostFluidSlot<F> extends AbstractSlotWidget implements IGhostDropTarget {

    private final Supplier<F> fluidSupplier;
    private final Consumer<F> onSetFluid;
    private Supplier<Object> carriedStackSupplier;
    private Function<Object, F> fluidExtractor;
    private Predicate<Object> acceptFilter;
    private Function<F, IDrawable> fluidRenderer;

    public GhostFluidSlot(Supplier<F> fluidSupplier, Consumer<F> onSetFluid) {
        this.fluidSupplier = fluidSupplier;
        this.onSetFluid = onSetFluid;
        backgroundThemeSlot(xyz.eaker.etuilib.render.ThemeSlot.FLUID_SLOT);
    }

    public GhostFluidSlot<F> carriedStackSupplier(Supplier<Object> carriedStackSupplier) {
        this.carriedStackSupplier = carriedStackSupplier;
        return this;
    }

    /**
     * Converts a carried item container or dropped JIV ingredient into a fluid sample {@code F},
     * returning {@code null} if the object does not contain/represent a valid fluid.
     */
    public GhostFluidSlot<F> fluidExtractor(Function<Object, F> fluidExtractor) {
        this.fluidExtractor = fluidExtractor;
        return this;
    }

    public GhostFluidSlot<F> acceptFilter(Predicate<Object> filter) {
        this.acceptFilter = filter;
        return this;
    }

    public GhostFluidSlot<F> fluidRenderer(Function<F, IDrawable> fluidRenderer) {
        this.fluidRenderer = fluidRenderer;
        return this;
    }

    @Override
    public Object hoveredResource() {
        return fluidSupplier != null ? fluidSupplier.get() : null;
    }

    @Override
    public Rect dropBounds() {
        return globalRect;
    }

    @Override
    public boolean canAcceptDrop(Object ingredient) {
        if (!isEffectivelyEnabled() || !isWithinClipBounds() || ingredient == null) {
            return false;
        }
        if (acceptFilter != null && !acceptFilter.test(ingredient)) {
            return false;
        }
        return extractFluid(ingredient) != null;
    }

    @Override
    public boolean acceptDrop(Object ingredient) {
        if (!canAcceptDrop(ingredient) || onSetFluid == null) {
            return false;
        }
        F extracted = extractFluid(ingredient);
        if (extracted == null) return false;
        if (root != null) root.playClickSound();
        onSetFluid.accept(extracted);
        return true;
    }

    @SuppressWarnings("unchecked")
    private F extractFluid(Object raw) {
        if (raw == null) return null;
        if (fluidExtractor != null) {
            return fluidExtractor.apply(raw);
        }
        try {
            return (F) raw;
        } catch (ClassCastException e) {
            return null;
        }
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        return isEffectivelyEnabled() ? UICursor.POINTER : UICursor.NOT_ALLOWED;
    }

    @Override
    protected void onRenderContent(IUICanvas canvas, Rect inner) {
        F fluid = fluidSupplier != null ? fluidSupplier.get() : null;
        if (fluid == null) return;
        if (fluidRenderer != null) {
            IDrawable d = fluidRenderer.apply(fluid);
            if (d != null) {
                d.draw(canvas, inner);
            }
        } else if (!canvas.drawFluid(fluid, inner.x(), inner.y(), inner.width(), inner.height())) {
            canvas.fillRect(inner.x(), inner.y(), inner.width(), inner.height(), 0xFF3A8FE8);
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (!isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.MouseDown || event instanceof IUIEvent.MouseClick) {
                event.consume();
            }
            return;
        }
        if (event instanceof IUIEvent.MouseDown down) {
            down.consume();
            return;
        }
        if (event instanceof IUIEvent.MouseClick click && onSetFluid != null) {
            if (click.button() == 1 || click.button() == 2) {
                if (hoveredResource() != null) {
                    if (root != null) root.playClickSound();
                    onSetFluid.accept(null);
                }
                click.consume();
                return;
            }
            if (click.button() == 0) {
                Object carried = carriedStackSupplier != null ? carriedStackSupplier.get() : null;
                if (carried == null) {
                    if (hoveredResource() != null) {
                        if (root != null) root.playClickSound();
                        onSetFluid.accept(null);
                    }
                } else {
                    F extracted = extractFluid(carried);
                    // Reject non-fluid items silently without clearing existing filter
                    if (extracted != null && (acceptFilter == null || acceptFilter.test(carried))) {
                        if (root != null) root.playClickSound();
                        onSetFluid.accept(extracted);
                    }
                }
                click.consume();
                return;
            }
        }
        super.onEvent(event);
    }
}
