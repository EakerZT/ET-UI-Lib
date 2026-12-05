package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.UICursor;
import xyz.eaker.etuilib.core.IUIEvent;
import xyz.eaker.etuilib.render.IDrawable;
import xyz.eaker.etuilib.render.IUICanvas;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Fluid tank/slot widget supporting bottom-up fluid fill level rendering, compact mB/B formatting,
 * container click callbacks (fill/drain), underlay hint icons, and {@link xyz.eaker.etuilib.core.IResourceHoverable}.
 */
public class FluidSlotWidget<F> extends AbstractSlotWidget {

    private final Supplier<F> fluidSupplier;
    private final LongSupplier amountSupplier;
    private final LongSupplier capacitySupplier;
    private Function<F, IDrawable> fluidRenderer;
    private Consumer<IUIEvent.MouseClick> onInteract;
    private boolean showAmountText = true;
    private boolean fillBarMode = true;

    public FluidSlotWidget(Supplier<F> fluidSupplier, LongSupplier amountSupplier, LongSupplier capacitySupplier) {
        this.fluidSupplier = fluidSupplier;
        this.amountSupplier = amountSupplier;
        this.capacitySupplier = capacitySupplier;
        backgroundThemeSlot(xyz.eaker.etuilib.render.ThemeSlot.FLUID_SLOT);
    }

    public FluidSlotWidget<F> fluidRenderer(Function<F, IDrawable> renderer) {
        this.fluidRenderer = renderer;
        return this;
    }

    public FluidSlotWidget<F> onInteract(Consumer<IUIEvent.MouseClick> handler) {
        this.onInteract = handler;
        return this;
    }

    public FluidSlotWidget<F> showAmountText(boolean show) {
        this.showAmountText = show;
        return this;
    }

    public FluidSlotWidget<F> fillBarMode(boolean fillByRatio) {
        this.fillBarMode = fillByRatio;
        return this;
    }

    public long currentAmount() {
        return amountSupplier != null ? Math.max(0L, amountSupplier.getAsLong()) : 0L;
    }

    public long currentCapacity() {
        return capacitySupplier != null ? Math.max(0L, capacitySupplier.getAsLong()) : 0L;
    }

    public float fillRatio() {
        long cap = currentCapacity();
        if (cap <= 0L) return currentAmount() > 0L ? 1f : 0f;
        return Math.max(0f, Math.min(1f, (float) currentAmount() / cap));
    }

    @Override
    public Object hoveredResource() {
        if (currentAmount() <= 0L || fluidSupplier == null) return null;
        return fluidSupplier.get();
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        if (!isEffectivelyEnabled()) return UICursor.NOT_ALLOWED;
        return onInteract != null ? UICursor.POINTER : UICursor.DEFAULT;
    }

    @Override
    protected void onRenderContent(IUICanvas canvas, Rect inner) {
        long amount = currentAmount();
        if (amount <= 0L || fluidSupplier == null) return;
        F fluid = fluidSupplier.get();
        if (fluid == null) return;

        int drawH = fillBarMode
                ? Math.max(1, Math.round(inner.height() * fillRatio()))
                : inner.height();
        Rect fluidRect = new Rect(inner.x(), inner.bottom() - drawH, inner.width(), drawH);

        if (fluidRenderer != null) {
            IDrawable d = fluidRenderer.apply(fluid);
            if (d != null) {
                d.draw(canvas, fluidRect);
            }
        } else if (!canvas.drawFluid(fluid, fluidRect.x(), fluidRect.y(), fluidRect.width(), fluidRect.height())) {
            canvas.fillRect(fluidRect.x(), fluidRect.y(), fluidRect.width(), fluidRect.height(), 0xFF3A8FE8);
        }

        if (showAmountText) {
            String text = formatFluidAmount(amount);
            int tw = canvas.measureTextWidth(text);
            int tx = inner.right() - tw;
            int ty = inner.bottom() - canvas.fontHeight() + 1;
            canvas.drawText(text, tx, ty, 0xFFFFFFFF, true);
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
        if (event instanceof IUIEvent.MouseDown down && onInteract != null) {
            down.consume();
            return;
        }
        if (event instanceof IUIEvent.MouseClick click && onInteract != null) {
            if (root != null) root.playClickSound();
            onInteract.accept(click);
            click.consume();
            return;
        }
        super.onEvent(event);
    }

    public static String formatFluidAmount(long millibuckets) {
        if (millibuckets < 1000L) return millibuckets + "mB";
        if (millibuckets < 1_000_000L) {
            double buckets = millibuckets / 1000.0;
            return buckets == Math.floor(buckets) ? ((long) buckets) + "B" : String.format("%.1fB", buckets);
        }
        if (millibuckets < 1_000_000_000L) {
            return String.format("%.1fKB", millibuckets / 1_000_000.0);
        }
        return String.format("%.1fMB", millibuckets / 1_000_000_000.0);
    }
}
