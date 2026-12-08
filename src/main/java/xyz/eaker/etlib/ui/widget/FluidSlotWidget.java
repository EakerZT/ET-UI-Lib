package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.UITheme;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Fluid tank/slot widget supporting bottom-up fluid fill level rendering, compact mB formatting
 * (e.g. {@code 1}, {@code 1K}, {@code 1M}, or {@code 1mB}, {@code 1KmB}, {@code 1MmB} with unit enabled),
 * theme-inherited amount display flags, container click callbacks (fill/drain), underlay hint icons,
 * and {@link xyz.eaker.etlib.ui.core.IResourceHoverable}.
 */
public class FluidSlotWidget<F> extends AbstractSlotWidget {

    private final Supplier<F> fluidSupplier;
    private final LongSupplier amountSupplier;
    private final LongSupplier capacitySupplier;
    private Function<F, IDrawable> fluidRenderer;
    private Consumer<IUIEvent.MouseClick> onInteract;
    private boolean showAmountText = true;
    private Boolean showUnit;
    private Boolean formatAmount;
    private boolean fillBarMode = true;

    public FluidSlotWidget(Supplier<F> fluidSupplier, LongSupplier amountSupplier, LongSupplier capacitySupplier) {
        this.fluidSupplier = fluidSupplier;
        this.amountSupplier = amountSupplier;
        this.capacitySupplier = capacitySupplier;
        backgroundThemeSlot(xyz.eaker.etlib.ui.render.ThemeSlot.FLUID_SLOT);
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

    /**
     * Overrides whether the {@code mB} unit suffix is shown. When not set, inherits {@link UITheme#fluidShowUnit()}
     * (default {@code false}).
     */
    public FluidSlotWidget<F> showUnit(boolean showUnit) {
        this.showUnit = showUnit;
        return this;
    }

    /**
     * Overrides whether large mB amounts are compacted with SI prefixes ({@code K/M/G/T...}).
     * When not set, inherits {@link UITheme#fluidFormatAmount()} (default {@code true}).
     */
    public FluidSlotWidget<F> formatAmount(boolean formatAmount) {
        this.formatAmount = formatAmount;
        return this;
    }

    public boolean resolvedShowUnit(UITheme theme) {
        if (showUnit != null) return showUnit;
        return theme != null && theme.fluidShowUnit();
    }

    public boolean resolvedFormatAmount(UITheme theme) {
        if (formatAmount != null) return formatAmount;
        return theme == null || theme.fluidFormatAmount();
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
        return isEffectivelyEnabled() ? UICursor.DEFAULT : UICursor.NOT_ALLOWED;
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
            UITheme theme = canvas.theme();
            String text = formatFluidAmount(amount, resolvedShowUnit(theme), resolvedFormatAmount(theme));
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
            onInteract.accept(click);
            click.consume();
            return;
        }
        super.onEvent(event);
    }

    public static String formatFluidAmount(long millibuckets) {
        return formatFluidAmount(millibuckets, false, true);
    }

    public static String formatFluidAmount(long millibuckets, boolean showUnit, boolean formatAmount) {
        long amount = Math.max(0L, millibuckets);
        String number = formatAmount ? formatCompactMillibuckets(amount) : Long.toString(amount);
        return showUnit ? number + "mB" : number;
    }

    private static String formatCompactMillibuckets(long millibuckets) {
        if (millibuckets < 1_000L) return Long.toString(millibuckets);
        if (millibuckets < 1_000_000L) return formatScaled(millibuckets, 1_000.0, "K");
        if (millibuckets < 1_000_000_000L) return formatScaled(millibuckets, 1_000_000.0, "M");
        if (millibuckets < 1_000_000_000_000L) return formatScaled(millibuckets, 1_000_000_000.0, "G");
        if (millibuckets < 1_000_000_000_000_000L) return formatScaled(millibuckets, 1_000_000_000_000.0, "T");
        if (millibuckets < 1_000_000_000_000_000_000L) return formatScaled(millibuckets, 1_000_000_000_000_000.0, "P");
        return formatScaled(millibuckets, 1_000_000_000_000_000_000.0, "E");
    }

    private static String formatScaled(long value, double divisor, String suffix) {
        double scaled = value / divisor;
        if (scaled >= 100.0 || scaled == Math.floor(scaled)) {
            return ((long) Math.floor(scaled)) + suffix;
        }
        long tenths = Math.round(scaled * 10.0);
        if (tenths % 10L == 0L) {
            return (tenths / 10L) + suffix;
        }
        return String.format(Locale.ROOT, "%.1f%s", tenths / 10.0, suffix);
    }
}
