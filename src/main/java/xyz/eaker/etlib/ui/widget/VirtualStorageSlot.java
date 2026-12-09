package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Virtual storage slot for high-capacity warehouse/terminal grids supporting {@code long} quantities
 * (auto-formatted as {@code 1.2K}, {@code 3.4M}, {@code 5.6G}), custom resource icons, and custom
 * network interaction callbacks.
 */
public class VirtualStorageSlot<K> extends AbstractSlotWidget {

    private final Supplier<K> keySupplier;
    private final LongSupplier countSupplier;
    private Function<K, IDrawable> iconRenderer;
    private Consumer<IUIEvent.MouseClick> onInteract;
    private boolean fluidUnit = false;
    private boolean playClickSound = false;

    public VirtualStorageSlot(Supplier<K> keySupplier, LongSupplier countSupplier) {
        this.keySupplier = keySupplier;
        this.countSupplier = countSupplier;
    }

    public VirtualStorageSlot<K> iconRenderer(Function<K, IDrawable> iconRenderer) {
        this.iconRenderer = iconRenderer;
        return this;
    }

    public VirtualStorageSlot<K> onInteract(Consumer<IUIEvent.MouseClick> onInteract) {
        this.onInteract = onInteract;
        return this;
    }

    public VirtualStorageSlot<K> fluidUnit(boolean fluidUnit) {
        this.fluidUnit = fluidUnit;
        return this;
    }

    public VirtualStorageSlot<K> playClickSound(boolean playClickSound) {
        this.playClickSound = playClickSound;
        return this;
    }

    public long currentCount() {
        return countSupplier != null ? Math.max(0L, countSupplier.getAsLong()) : 0L;
    }

    @Override
    public Object hoveredResource() {
        if (currentCount() <= 0L || keySupplier == null) return null;
        return keySupplier.get();
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        return isEffectivelyEnabled() ? UICursor.DEFAULT : UICursor.NOT_ALLOWED;
    }

    @Override
    protected void onRenderContent(IUICanvas canvas, Rect inner) {
        K key = keySupplier != null ? keySupplier.get() : null;
        long count = currentCount();
        if (key == null || count <= 0L) return;

        if (iconRenderer != null) {
            IDrawable d = iconRenderer.apply(key);
            if (d != null) {
                d.draw(canvas, inner);
            }
        }

        String label = fluidUnit ? FluidSlotWidget.formatFluidAmount(count, true, true) : formatCompactCount(count);
        if (!label.isEmpty()) {
            int tw = canvas.measureTextWidth(label);
            int tx = inner.right() - tw;
            int ty = inner.bottom() - canvas.fontHeight() + 1;
            canvas.drawText(label, tx, ty, 0xFFFFFFFF, true);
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
            if (playClickSound && root != null) root.playClickSound();
            onInteract.accept(click);
            click.consume();
            return;
        }
        super.onEvent(event);
    }

    public static String formatCompactCount(long count) {
        if (count <= 1L) return "";
        if (count < 1_000L) return Long.toString(count);
        if (count < 1_000_000L) return formatScaled(count, 1_000.0, "K");
        if (count < 1_000_000_000L) return formatScaled(count, 1_000_000.0, "M");
        if (count < 1_000_000_000_000L) return formatScaled(count, 1_000_000_000.0, "G");
        if (count < 1_000_000_000_000_000L) return formatScaled(count, 1_000_000_000_000.0, "T");
        if (count < 1_000_000_000_000_000_000L) return formatScaled(count, 1_000_000_000_000_000_000.0, "P");
        return formatScaled(count, 1_000_000_000_000_000_000.0, "E");
    }

    private static String formatScaled(long value, double divisor, String suffix) {
        double scaled = value / divisor;
        if (scaled >= 100.0 || scaled == Math.floor(scaled)) {
            return ((long) Math.floor(scaled)) + suffix;
        }
        return String.format("%.1f%s", scaled, suffix);
    }
}
