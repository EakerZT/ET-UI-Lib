package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.ThemeSlot;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Dedicated compact icon button widget (defaults to 18x18, 5-state themed icon-button texture:
 * normal / hover / selected / selected-hover / disabled).
 *
 * <p>Completely separate from text {@link Button}; supports static or dynamic {@link Supplier} icons,
 * {@link #center()} (higher priority than {@link #iconPadding(int)}), explicit {@link #iconSize(int, int)},
 * and custom {@link #hoverOverlay(IDrawable)}.
 */
public class IconButton extends UIElement {

    private Supplier<IDrawable> iconSupplier;
    private int iconPadding = 0;
    private Integer iconWidth;
    private Integer iconHeight;
    private boolean centered = false;
    private IDrawable hoverOverlay;
    private Integer bgColor;
    private Integer hoverBgColor;
    private Integer selectedBgColor;

    private BooleanSupplier selectedCondition;
    private BooleanSupplier actionCondition;
    private boolean selectionMode = false;
    private boolean playSoundOnClick = true;

    public IconButton() {
        size(18, 18);
    }

    public IconButton(IDrawable icon) {
        this();
        icon(icon);
    }

    public IconButton(Supplier<IDrawable> iconSupplier) {
        this();
        icon(iconSupplier);
    }

    public IconButton icon(IDrawable icon) {
        this.iconSupplier = icon != null ? () -> icon : null;
        return this;
    }

    /**
     * Sets a dynamic icon supplier evaluated on each render pass (e.g. toggling play/pause,
     * lock/unlock, or redstone mode icons without rebuilding the button).
     */
    public IconButton icon(Supplier<IDrawable> iconSupplier) {
        this.iconSupplier = iconSupplier;
        return this;
    }

    public IDrawable currentIcon() {
        return iconSupplier != null ? iconSupplier.get() : null;
    }

    /**
     * Insets the button icon equally from all 4 edges (e.g. {@code iconPadding(2)} keeps icon inside 2px border).
     * Ignored when {@link #center()} is enabled.
     */
    public IconButton iconPadding(int padding) {
        this.iconPadding = Math.max(0, padding);
        return this;
    }

    /**
     * Sets an explicit pixel size for the icon centered inside the button bounds (e.g. 12x12 inside 16x16 button).
     */
    public IconButton iconSize(int width, int height) {
        this.iconWidth = Math.max(1, width);
        this.iconHeight = Math.max(1, height);
        return this;
    }

    /**
     * Centers the icon inside the button bounds, taking priority over {@link #iconPadding(int)}.
     * Uses {@link #iconSize(int, int)} if configured, otherwise centers a 16x16 (clamped to button bounds) icon.
     */
    public IconButton center() {
        return center(true);
    }

    public IconButton center(boolean centered) {
        this.centered = centered;
        return this;
    }

    public boolean isCentered() {
        return centered;
    }

    public IconButton hoverOverlay(IDrawable hoverOverlay) {
        this.hoverOverlay = hoverOverlay;
        return this;
    }

    public IconButton colors(int normalBg, int hoverBg) {
        this.bgColor = normalBg;
        this.hoverBgColor = hoverBg;
        return this;
    }

    public IconButton selectedColor(int selectedBg) {
        this.selectedBgColor = selectedBg;
        return this;
    }

    @Override
    public IconButton enabled(boolean enabled) {
        super.enabled(enabled);
        return this;
    }

    @Override
    public IconButton enabledWhen(BooleanSupplier condition) {
        super.enabledWhen(condition);
        return this;
    }

    public IconButton selectedWhen(BooleanSupplier condition) {
        this.selectedCondition = condition;
        return this;
    }

    public IconButton selectionMode(boolean selectionMode) {
        this.selectionMode = selectionMode;
        return this;
    }

    public IconButton onlyWhen(BooleanSupplier condition) {
        this.actionCondition = condition;
        return this;
    }

    public IconButton playSoundOnClick(boolean playSound) {
        this.playSoundOnClick = playSound;
        return this;
    }

    public boolean isSelected() {
        return selectedCondition != null && selectedCondition.getAsBoolean();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        return new Size(18, 18);
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        if (!isEffectivelyEnabled()) return UICursor.NOT_ALLOWED;
        boolean noOp = (selectionMode && isSelected())
                || (actionCondition != null && !actionCondition.getAsBoolean());
        return noOp ? UICursor.DEFAULT : UICursor.POINTER;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        boolean active = isEffectivelyEnabled();
        boolean selected = isSelected();
        boolean hovered = active && root != null && root.hoveredElement() == this;

        if (background == null) {
            String slotKey = !active
                    ? ThemeSlot.ICON_BUTTON_DISABLED
                    : (selected
                    ? (hovered ? ThemeSlot.ICON_BUTTON_SELECTED_HOVER : ThemeSlot.ICON_BUTTON_SELECTED)
                    : (hovered ? ThemeSlot.ICON_BUTTON_HOVER : ThemeSlot.ICON_BUTTON));
            boolean hasCustomColor = (bgColor != null || hoverBgColor != null || selectedBgColor != null);
            if (hasCustomColor || !canvas.drawThemed(slotKey, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), effectiveTint())) {
                int normal = bgColor != null ? bgColor : t.buttonBg();
                int hover = hoverBgColor != null ? hoverBgColor : t.buttonHoverBg();
                int sel = selectedBgColor != null ? selectedBgColor : t.buttonSelectedBg();
                int bg = !active ? t.buttonDisabledBg() : (selected ? sel : (hovered ? hover : normal));
                int topLight = selected ? t.panelDark() : t.panelLight();
                int bottomDark = selected ? t.panelLight() : t.panelDark();
                canvas.drawBevelPanel(
                        globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(),
                        bg, topLight, bottomDark, t.panelBorder()
                );
            }
        }

        IDrawable activeIcon = currentIcon();
        if (activeIcon != null) {
            activeIcon.draw(canvas, resolveIconRect());
        }
        if (hovered && hoverOverlay != null) {
            hoverOverlay.draw(canvas, globalRect);
        }
    }

    public Rect resolveIconRect() {
        if (centered) {
            int iw = iconWidth != null ? iconWidth : Math.min(16, globalRect.width());
            int ih = iconHeight != null ? iconHeight : Math.min(16, globalRect.height());
            int ix = globalRect.x() + (globalRect.width() - iw) / 2;
            int iy = globalRect.y() + (globalRect.height() - ih) / 2;
            return new Rect(ix, iy, iw, ih);
        }
        if (iconWidth != null && iconHeight != null) {
            int ix = globalRect.x() + (globalRect.width() - iconWidth) / 2;
            int iy = globalRect.y() + (globalRect.height() - iconHeight) / 2;
            return new Rect(ix, iy, iconWidth, iconHeight);
        }
        if (iconPadding > 0) {
            int iw = Math.max(0, globalRect.width() - iconPadding * 2);
            int ih = Math.max(0, globalRect.height() - iconPadding * 2);
            return new Rect(globalRect.x() + iconPadding, globalRect.y() + iconPadding, iw, ih);
        }
        return globalRect;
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
        if (event instanceof IUIEvent.MouseClick click) {
            boolean noOp = (selectionMode && isSelected())
                    || (actionCondition != null && !actionCondition.getAsBoolean());
            if (!noOp) {
                if (playSoundOnClick && root != null) {
                    root.playClickSound();
                }
                if (onClick != null) {
                    onClick.accept(click);
                }
            }
            click.consume();
            return;
        }
        super.onEvent(event);
    }
}
