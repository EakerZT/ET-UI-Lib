package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.render.ThemeSlot;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Horizontal numeric slider supporting continuous float or discrete integer values,
 * drag & track-click scrubbing, mouse wheel stepping, Left/Right keyboard nudging,
 * and centered plain or rich ({@code Component}) label formatting.
 */
public class Slider extends UIElement {

    private static final int KEY_RIGHT = 262;
    private static final int KEY_LEFT = 263;

    private final float min;
    private final float max;
    private float step;
    private final State<Float> floatState;
    private final State<Integer> intState;

    private int thumbWidth = 8;
    private boolean wheelEnabled = true;
    private Function<Float, ?> labelFormatter;
    private Integer textColor;
    private Consumer<Float> onChange;
    private boolean dragging = false;

    private Slider(float min, float max, float step, State<Float> floatState, State<Integer> intState) {
        if (max < min) {
            throw new IllegalArgumentException("Slider max (" + max + ") must be >= min (" + min + ")");
        }
        this.min = min;
        this.max = max;
        this.step = Math.max(0f, step);
        this.floatState = floatState;
        this.intState = intState;
        focusable(true);
        size(120, 16);
    }

    public static Slider ofFloat(State<Float> state, float min, float max) {
        return new Slider(min, max, 0f, Objects.requireNonNull(state), null);
    }

    public static Slider ofFloat(State<Float> state, float min, float max, float step) {
        return new Slider(min, max, step, Objects.requireNonNull(state), null);
    }

    public static Slider ofInt(State<Integer> state, int min, int max) {
        return new Slider(min, max, 1f, null, Objects.requireNonNull(state));
    }

    public static Slider ofInt(State<Integer> state, int min, int max, int step) {
        return new Slider(min, max, Math.max(1, step), null, Objects.requireNonNull(state));
    }

    public Slider step(float step) {
        this.step = Math.max(0f, step);
        return this;
    }

    public Slider thumbWidth(int thumbWidth) {
        this.thumbWidth = Math.max(4, thumbWidth);
        return this;
    }

    public Slider wheelEnabled(boolean enabled) {
        this.wheelEnabled = enabled;
        return this;
    }

    /**
     * Formats the centered overlay label (may return a {@code String} or platform rich text such as {@code Component}).
     */
    public Slider format(Function<Float, ?> formatter) {
        this.labelFormatter = formatter;
        return this;
    }

    public Slider formatInt(Function<Integer, ?> formatter) {
        this.labelFormatter = formatter != null ? v -> formatter.apply(Math.round(v)) : null;
        return this;
    }

    public Slider textColor(int argb) {
        this.textColor = argb;
        return this;
    }

    public Slider onChange(Consumer<Float> onChange) {
        this.onChange = onChange;
        return this;
    }

    public float min() {
        return min;
    }

    public float max() {
        return max;
    }

    public float currentValue() {
        float raw = intState != null
                ? (intState.get() != null ? intState.get() : min)
                : (floatState.get() != null ? floatState.get() : min);
        return clampAndSnap(raw);
    }

    public float normalizedRatio() {
        if (max <= min) return 0f;
        return Math.max(0f, Math.min(1f, (currentValue() - min) / (max - min)));
    }

    public void setValue(float value) {
        float next = clampAndSnap(value);
        if (intState != null) {
            int nextInt = Math.round(next);
            Integer prev = intState.peek();
            if (prev == null || prev != nextInt) {
                intState.set(nextInt);
                if (onChange != null) onChange.accept((float) nextInt);
            }
        } else {
            Float prev = floatState.peek();
            if (prev == null || Math.abs(prev - next) > 1e-6f) {
                floatState.set(next);
                if (onChange != null) onChange.accept(next);
            }
        }
    }

    private float clampAndSnap(float v) {
        float clamped = Math.max(min, Math.min(max, v));
        if (step > 0f && max > min) {
            float steps = Math.round((clamped - min) / step);
            clamped = Math.max(min, Math.min(max, min + steps * step));
        }
        return clamped;
    }

    private void updateFromMouseX(double mouseX) {
        int trackW = Math.max(1, globalRect.width() - thumbWidth);
        double rel = (mouseX - (globalRect.x() + thumbWidth / 2.0)) / trackW;
        float ratio = (float) Math.max(0.0, Math.min(1.0, rel));
        setValue(min + ratio * (max - min));
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int w = fixedWidth != null ? fixedWidth : (constraints.hasBoundedWidth() ? Math.min(120, constraints.maxW()) : 120);
        int h = fixedHeight != null ? fixedHeight : 16;
        return new Size(w, h);
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        if (!isEffectivelyEnabled()) return UICursor.NOT_ALLOWED;
        return UICursor.POINTER;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        boolean active = isEffectivelyEnabled();
        boolean hovered = active && (dragging || (root != null && root.hoveredElement() == this));
        int tint = effectiveTint();

        // 1. Track background (always steady, no hover highlight)
        if (!canvas.drawThemed(ThemeSlot.SLIDER_TRACK, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint)) {
            canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBg());
            canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBorder());
        }

        // 2. Thumb knob
        int travel = Math.max(0, globalRect.width() - thumbWidth);
        int thumbX = globalRect.x() + Math.round(normalizedRatio() * travel);
        String thumbSlot = !active
                ? ThemeSlot.BUTTON_DISABLED
                : (hovered ? ThemeSlot.SLIDER_HANDLE_HOVER : ThemeSlot.SLIDER_HANDLE);
        if (!canvas.drawThemed(thumbSlot, thumbX, globalRect.y(), thumbWidth, globalRect.height(), tint)) {
            int bg = !active ? t.buttonDisabledBg() : (hovered ? t.buttonHoverBg() : t.buttonBg());
            canvas.drawBevelPanel(thumbX, globalRect.y(), thumbWidth, globalRect.height(), bg, t.panelLight(), t.panelDark(), t.panelBorder());
        }

        // 3. Centered label overlay
        if (labelFormatter != null) {
            Object label = labelFormatter.apply(currentValue());
            if (label != null) {
                int tc = textColor != null ? textColor : (active ? t.buttonText() : t.buttonDisabledText());
                if (label instanceof String s) {
                    if (!s.isEmpty()) {
                        int tw = canvas.measureTextWidth(s);
                        int tx = globalRect.x() + (globalRect.width() - tw) / 2;
                        int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
                        canvas.drawText(s, tx, ty, tc, true);
                    }
                } else {
                    int tw = canvas.measureRichTextWidth(label);
                    int tx = globalRect.x() + (globalRect.width() - tw) / 2;
                    int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
                    canvas.drawRichText(label, tx, ty, tc, true);
                }
            }
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (!isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.MouseDown || event instanceof IUIEvent.MouseDrag || event instanceof IUIEvent.MouseScroll) {
                event.consume();
            }
            return;
        }
        switch (event) {
            case IUIEvent.MouseDown down -> {
                if (down.button() == 0) {
                    dragging = true;
                    updateFromMouseX(down.mouseX());
                    if (root != null) root.playClickSound();
                    down.consume();
                }
            }
            case IUIEvent.MouseDrag drag -> {
                if (dragging) {
                    updateFromMouseX(drag.mouseX());
                    drag.consume();
                }
            }
            case IUIEvent.MouseUp up -> {
                if (dragging) {
                    dragging = false;
                    up.consume();
                }
            }
            case IUIEvent.MouseScroll scroll -> {
                if (wheelEnabled && max > min) {
                    float delta = step > 0f ? step : (max - min) * 0.05f;
                    setValue(currentValue() + (scroll.deltaY() > 0 ? delta : -delta));
                    scroll.consume();
                }
            }
            case IUIEvent.KeyDown key -> {
                if (max > min && (key.keyCode() == KEY_LEFT || key.keyCode() == KEY_RIGHT)) {
                    float delta = step > 0f ? step : (max - min) * 0.05f;
                    setValue(currentValue() + (key.keyCode() == KEY_RIGHT ? delta : -delta));
                    key.consume();
                }
            }
            default -> super.onEvent(event);
        }
    }
}
