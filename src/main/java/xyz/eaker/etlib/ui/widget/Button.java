package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.core.Reactive;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.ThemeSlot;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Standard text button widget using the 3-state themed button texture
 * ({@link ThemeSlot#BUTTON}, {@link ThemeSlot#BUTTON_HOVER}, {@link ThemeSlot#BUTTON_DISABLED}).
 *
 * <p>For compact icon buttons, use {@link IconButton} ({@link UI#iconButton}).
 */
public class Button extends UIElement {

    private Supplier<String> textSupplier;
    private Supplier<?> richTextSupplier;
    private Reactive.Effect textEffect;
    private Object lastTrackedText;
    private Integer textColor;
    private Boolean textShadowOverride;
    private Integer bgColor;
    private Integer hoverBgColor;
    private Integer selectedBgColor;

    private BooleanSupplier selectedCondition;
    private BooleanSupplier actionCondition;
    private boolean selectionMode = false;
    private boolean playSoundOnClick = true;

    public Button() {
        height(18);
    }

    public Button(String text) {
        this.textSupplier = () -> text;
        height(18);
    }

    public static Button ofRich(Object component) {
        Button b = new Button("");
        b.richText(component);
        return b;
    }

    public static Button ofRich(Supplier<?> richTextSupplier) {
        Button b = new Button("");
        b.richText(richTextSupplier);
        return b;
    }

    public Button text(String text) {
        this.richTextSupplier = null;
        this.textSupplier = () -> text;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Button text(Supplier<String> supplier) {
        this.richTextSupplier = null;
        this.textSupplier = supplier;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Button richText(Object component) {
        this.textSupplier = null;
        this.richTextSupplier = () -> component;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Button richText(Supplier<?> supplier) {
        this.textSupplier = null;
        this.richTextSupplier = supplier;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    @Override
    protected void onMount() {
        rebindTextEffect();
    }

    @Override
    protected void onUnmount() {
        if (textEffect != null) {
            textEffect.dispose();
            textEffect = null;
        }
        lastTrackedText = null;
    }

    private void rebindTextEffect() {
        if (textEffect != null) {
            textEffect.dispose();
            textEffect = null;
        }
        lastTrackedText = null;
        if (root == null || (textSupplier == null && richTextSupplier == null)) return;
        textEffect = Reactive.effect(() -> {
            Object now = currentTextContent();
            if (lastTrackedText != null && !Objects.equals(lastTrackedText, now)) {
                if (fixedWidth == null) {
                    markLayoutDirty();
                }
            }
            lastTrackedText = now;
        });
    }

    private Object currentTextContent() {
        if (richTextSupplier != null) return richTextSupplier.get();
        return textSupplier != null ? textSupplier.get() : null;
    }

    public Button textColor(int argb) {
        this.textColor = argb;
        return this;
    }

    public Button textShadow(boolean shadow) {
        this.textShadowOverride = shadow;
        return this;
    }

    public Button colors(int normalBg, int hoverBg) {
        this.bgColor = normalBg;
        this.hoverBgColor = hoverBg;
        return this;
    }

    public Button selectedColor(int selectedBg) {
        this.selectedBgColor = selectedBg;
        return this;
    }

    @Override
    public Button enabled(boolean enabled) {
        super.enabled(enabled);
        return this;
    }

    @Override
    public Button enabledWhen(BooleanSupplier condition) {
        super.enabledWhen(condition);
        return this;
    }

    public Button selectedWhen(BooleanSupplier condition) {
        this.selectedCondition = condition;
        return this;
    }

    /**
     * Marks this button as a radio/selection item: clicking when already selected consumes
     * the click silently without playing click sound or re-invoking {@code onClick}.
     */
    public Button selectionMode(boolean selectionMode) {
        this.selectionMode = selectionMode;
        return this;
    }

    /**
     * Optional guard: when false, clicks are consumed silently without sound or action.
     */
    public Button onlyWhen(BooleanSupplier condition) {
        this.actionCondition = condition;
        return this;
    }

    public Button playSoundOnClick(boolean playSound) {
        this.playSoundOnClick = playSound;
        return this;
    }

    public boolean isSelected() {
        return selectedCondition != null && selectedCondition.getAsBoolean();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Object content = currentTextContent();
        if (content != null) {
            if (content instanceof String text) {
                if (!text.isEmpty()) {
                    int tw = root != null ? root.measureTextWidth(text) : text.length() * 6;
                    return new Size(Math.max(20, tw + 12), 18);
                }
            } else {
                int tw = root != null ? root.measureRichTextWidth(content) : content.toString().length() * 6;
                if (tw > 0) {
                    return new Size(Math.max(20, tw + 12), 18);
                }
            }
        }
        return new Size(20, 18);
    }

    @Override
    public xyz.eaker.etlib.ui.core.UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        if (!isEffectivelyEnabled()) return xyz.eaker.etlib.ui.core.UICursor.NOT_ALLOWED;
        boolean noOp = (selectionMode && isSelected())
                || (actionCondition != null && !actionCondition.getAsBoolean());
        return noOp ? xyz.eaker.etlib.ui.core.UICursor.DEFAULT : xyz.eaker.etlib.ui.core.UICursor.POINTER;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        boolean active = isEffectivelyEnabled();
        boolean selected = isSelected();
        boolean hovered = active && root != null && root.hoveredElement() == this;

        if (background == null) {
            String slotKey = !active
                    ? ThemeSlot.BUTTON_DISABLED
                    : (hovered ? ThemeSlot.BUTTON_HOVER : ThemeSlot.BUTTON);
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

        Object content = currentTextContent();
        if (content != null) {
            int tc = textColor != null ? textColor : t.buttonText();
            int finalColor = active ? tc : t.buttonDisabledText();
            boolean drawShadow = textShadowOverride != null ? textShadowOverride : t.buttonTextShadow();
            if (content instanceof String text) {
                if (!text.isEmpty()) {
                    int tw = canvas.measureTextWidth(text);
                    int tx = globalRect.x() + (globalRect.width() - tw) / 2;
                    int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
                    canvas.drawText(text, tx, ty, finalColor, drawShadow);
                }
            } else {
                int tw = canvas.measureRichTextWidth(content);
                int tx = globalRect.x() + (globalRect.width() - tw) / 2;
                int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
                canvas.drawRichText(content, tx, ty, finalColor, drawShadow);
            }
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
