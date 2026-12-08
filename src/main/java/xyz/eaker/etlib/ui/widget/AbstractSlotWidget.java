package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.IResourceHoverable;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.ThemeSlot;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Common base for all 18x18 Minecraft resource slot widgets (real item slots, fluid slots,
 * ghost sample slots, virtual storage slots).
 *
 * <p>Provides unified layered decoration:
 * <ol>
 *   <li>Themed slot recessed background ({@link ThemeSlot#SLOT} or custom theme slot)</li>
 *   <li>Underlay hint icon ({@link #hintOverlay(IDrawable, HintMode)}, e.g. battery/mold/fluid drop)</li>
 *   <li>Slot content ({@link #onRenderContent(IUICanvas, Rect)})</li>
 *   <li>Optional hover highlight</li>
 *   <li>Foreground overlay ({@link #foregroundOverlay(Supplier)}, e.g. lock/red-cross badge)</li>
 * </ol>
 */
public abstract class AbstractSlotWidget extends UIElement implements IResourceHoverable {

    public enum HintMode {
        /** Draw hint overlay only when the slot is currently empty (default). */
        WHEN_EMPTY,
        /** Always draw hint overlay beneath the slot content. */
        ALWAYS
    }

    protected String backgroundThemeSlot = ThemeSlot.SLOT;
    protected boolean showBackground = true;
    protected IDrawable hintOverlay;
    protected HintMode hintMode = HintMode.WHEN_EMPTY;
    protected Supplier<IDrawable> foregroundOverlaySupplier;
    protected boolean highlightOnHover = true;
    protected boolean vanillaDualHighlight = true;
    protected int hoverHighlightColor = 0x60FFFFFF;
    private BooleanSupplier emptyStateOverride;

    protected AbstractSlotWidget() {
        size(18, 18);
    }

    public AbstractSlotWidget backgroundThemeSlot(String slotKey) {
        this.backgroundThemeSlot = slotKey != null ? slotKey : ThemeSlot.SLOT;
        return this;
    }

    public AbstractSlotWidget showBackground(boolean show) {
        this.showBackground = show;
        return this;
    }

    /**
     * Sets an underlay hint icon drawn inside the 16x16 inner slot rect when the slot is empty.
     */
    public AbstractSlotWidget hintIcon(IDrawable hint) {
        return hintOverlay(hint, HintMode.WHEN_EMPTY);
    }

    public AbstractSlotWidget hintOverlay(IDrawable hint, HintMode mode) {
        this.hintOverlay = hint;
        this.hintMode = mode != null ? mode : HintMode.WHEN_EMPTY;
        return this;
    }

    public AbstractSlotWidget foregroundOverlay(IDrawable overlay) {
        this.foregroundOverlaySupplier = overlay != null ? () -> overlay : null;
        return this;
    }

    public AbstractSlotWidget foregroundOverlay(Supplier<IDrawable> overlaySupplier) {
        this.foregroundOverlaySupplier = overlaySupplier;
        return this;
    }

    public AbstractSlotWidget highlightOnHover(boolean highlight) {
        this.highlightOnHover = highlight;
        return this;
    }

    /**
     * Enables MC 1.21.2+/26.1 dual-layer slot highlight ({@link ThemeSlot#SLOT_HIGHLIGHT_BACK} under content +
     * {@link ThemeSlot#SLOT_HIGHLIGHT_FRONT} above content). Disable to use flat {@link #hoverHighlightColor(int)}.
     */
    public AbstractSlotWidget vanillaDualHighlight(boolean enabled) {
        this.vanillaDualHighlight = enabled;
        return this;
    }

    public AbstractSlotWidget hoverHighlightColor(int argb) {
        this.hoverHighlightColor = argb;
        this.vanillaDualHighlight = false;
        return this;
    }

    /**
     * Optional override to tell {@link HintMode#WHEN_EMPTY} whether the backing slot is empty.
     */
    public AbstractSlotWidget emptyWhen(BooleanSupplier emptySupplier) {
        this.emptyStateOverride = emptySupplier;
        return this;
    }

    public boolean isSlotEmpty() {
        if (emptyStateOverride != null) {
            return emptyStateOverride.getAsBoolean();
        }
        return hoveredResource() == null;
    }

    public Rect innerRect() {
        return new Rect(
                globalRect.x() + 1,
                globalRect.y() + 1,
                Math.max(0, globalRect.width() - 2),
                Math.max(0, globalRect.height() - 2)
        );
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        return new Size(18, 18);
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        int tint = effectiveTint();
        if (showBackground && background == null) {
            if (!canvas.drawThemed(backgroundThemeSlot, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint)) {
                canvas.drawSlotBackground(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint);
            }
        }

        Rect inner = innerRect();
        boolean hovered = highlightOnHover && isEffectivelyEnabled() && root != null && root.hoveredElement() == this;
        boolean useVanillaSprite = vanillaDualHighlight && inner.width() == 16 && inner.height() == 16;
        int outset = canvas.theme().slotHighlightOutset();
        int hlX = inner.x() - outset;
        int hlY = inner.y() - outset;
        int hlW = inner.width() + outset * 2;
        int hlH = inner.height() + outset * 2;

        if (hovered && useVanillaSprite) {
            canvas.drawThemed(ThemeSlot.SLOT_HIGHLIGHT_BACK, hlX, hlY, hlW, hlH);
        }

        if (hintOverlay != null && (hintMode == HintMode.ALWAYS || isSlotEmpty())) {
            hintOverlay.draw(canvas, inner);
        }

        onRenderContent(canvas, inner);

        if (hovered) {
            if (!useVanillaSprite || !canvas.drawThemed(ThemeSlot.SLOT_HIGHLIGHT_FRONT, hlX, hlY, hlW, hlH)) {
                canvas.fillRect(inner.x(), inner.y(), inner.width(), inner.height(), hoverHighlightColor);
            }
        }

        if (foregroundOverlaySupplier != null) {
            IDrawable fg = foregroundOverlaySupplier.get();
            if (fg != null) {
                fg.draw(canvas, inner);
            }
        }
    }

    /**
     * Subclasses render their fluid/item/quantity content inside the 16x16 inner rect.
     */
    protected void onRenderContent(IUICanvas canvas, Rect inner) {}

    @Override
    public Object hoveredResource() {
        return null;
    }
}
