package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.GhostDropTarget;
import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.UICursor;
import xyz.eaker.etuilib.core.UIEvent;
import xyz.eaker.etuilib.render.Drawable;
import xyz.eaker.etuilib.render.UICanvas;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Non-consuming ghost item filter/sample slot.
 * Does not register in vanilla {@code AbstractContainerMenu.slots}.
 * Supports click-to-set / click-empty-to-clear, optional wheel count adjustment,
 * and {@link GhostDropTarget} for JIV ingredient drag-and-drop.
 */
public class GhostItemSlot<I> extends AbstractSlotWidget implements GhostDropTarget {

    private final Supplier<I> sampleSupplier;
    private final Consumer<I> onSetSample;
    private Supplier<I> carriedItemSupplier;
    private Predicate<Object> acceptFilter;
    private Function<Object, I> dropConverter;
    private Function<I, Drawable> itemRenderer;
    private Consumer<Integer> onWheelAdjust;

    public GhostItemSlot(Supplier<I> sampleSupplier, Consumer<I> onSetSample) {
        this.sampleSupplier = sampleSupplier;
        this.onSetSample = onSetSample;
    }

    public GhostItemSlot<I> carriedItemSupplier(Supplier<I> carriedItemSupplier) {
        this.carriedItemSupplier = carriedItemSupplier;
        return this;
    }

    public GhostItemSlot<I> itemRenderer(Function<I, Drawable> itemRenderer) {
        this.itemRenderer = itemRenderer;
        return this;
    }

    public GhostItemSlot<I> acceptFilter(Predicate<Object> filter) {
        this.acceptFilter = filter;
        return this;
    }

    public GhostItemSlot<I> dropConverter(Function<Object, I> converter) {
        this.dropConverter = converter;
        return this;
    }

    public GhostItemSlot<I> onWheelAdjust(Consumer<Integer> onWheelAdjust) {
        this.onWheelAdjust = onWheelAdjust;
        return this;
    }

    @Override
    public Object hoveredResource() {
        return sampleSupplier != null ? sampleSupplier.get() : null;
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
        return acceptFilter == null || acceptFilter.test(ingredient);
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean acceptDrop(Object ingredient) {
        if (!canAcceptDrop(ingredient) || onSetSample == null) {
            return false;
        }
        I converted = dropConverter != null ? dropConverter.apply(ingredient) : (I) ingredient;
        if (converted == null) return false;
        if (root != null) root.playClickSound();
        onSetSample.accept(converted);
        return true;
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        return isEffectivelyEnabled() ? UICursor.POINTER : UICursor.NOT_ALLOWED;
    }

    @Override
    protected void onRenderContent(UICanvas canvas, Rect inner) {
        I sample = sampleSupplier != null ? sampleSupplier.get() : null;
        if (sample == null || itemRenderer == null) return;
        Drawable d = itemRenderer.apply(sample);
        if (d != null) {
            d.draw(canvas, inner);
        }
    }

    @Override
    public void onEvent(UIEvent event) {
        if (!isEffectivelyEnabled()) {
            if (event instanceof UIEvent.MouseDown || event instanceof UIEvent.MouseClick || event instanceof UIEvent.MouseScroll) {
                event.consume();
            }
            return;
        }
        if (event instanceof UIEvent.MouseDown down) {
            down.consume();
            return;
        }
        if (event instanceof UIEvent.MouseClick click && onSetSample != null) {
            if (click.button() == 1 || click.button() == 2) {
                // Right/middle click clears filter sample
                if (hoveredResource() != null) {
                    if (root != null) root.playClickSound();
                    onSetSample.accept(null);
                }
                click.consume();
                return;
            }
            if (click.button() == 0) {
                I carried = carriedItemSupplier != null ? carriedItemSupplier.get() : null;
                if (carried == null) {
                    if (hoveredResource() != null) {
                        if (root != null) root.playClickSound();
                        onSetSample.accept(null);
                    }
                } else if (acceptFilter == null || acceptFilter.test(carried)) {
                    if (root != null) root.playClickSound();
                    onSetSample.accept(carried);
                }
                click.consume();
                return;
            }
        }
        if (event instanceof UIEvent.MouseScroll scroll && onWheelAdjust != null && hoveredResource() != null) {
            int delta = scroll.deltaY() > 0 ? 1 : -1;
            onWheelAdjust.accept(delta);
            scroll.consume();
            return;
        }
        super.onEvent(event);
    }
}
