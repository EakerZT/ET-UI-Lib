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
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * Dual-handle horizontal range slider supporting continuous float or discrete integer [low, high] bounds.
 * Automatically picks the closer handle on press, enforces {@code low <= high}, and renders an accent
 * highlight bar between the two thumbs.
 */
public class RangeSlider extends UIElement {

    private enum ActiveHandle { NONE, LOW, HIGH }

    private final float min;
    private final float max;
    private float step;
    private final State<Float> lowFloatState;
    private final State<Float> highFloatState;
    private final State<Integer> lowIntState;
    private final State<Integer> highIntState;

    private int thumbWidth = 8;
    private BiFunction<Float, Float, ?> labelFormatter;
    private Integer rangeFillColor;
    private Integer textColor;
    private BiConsumer<Float, Float> onChange;
    private ActiveHandle activeHandle = ActiveHandle.NONE;

    private RangeSlider(
            float min, float max, float step,
            State<Float> lowFloat, State<Float> highFloat,
            State<Integer> lowInt, State<Integer> highInt
    ) {
        if (max < min) {
            throw new IllegalArgumentException("RangeSlider max (" + max + ") must be >= min (" + min + ")");
        }
        this.min = min;
        this.max = max;
        this.step = Math.max(0f, step);
        this.lowFloatState = lowFloat;
        this.highFloatState = highFloat;
        this.lowIntState = lowInt;
        this.highIntState = highInt;
        focusable(true);
        size(140, 16);
    }

    public static RangeSlider ofFloat(State<Float> lowState, State<Float> highState, float min, float max, float step) {
        return new RangeSlider(min, max, step,
                Objects.requireNonNull(lowState), Objects.requireNonNull(highState), null, null);
    }

    public static RangeSlider ofInt(State<Integer> lowState, State<Integer> highState, int min, int max, int step) {
        return new RangeSlider(min, max, Math.max(1, step),
                null, null, Objects.requireNonNull(lowState), Objects.requireNonNull(highState));
    }

    public RangeSlider thumbWidth(int width) {
        this.thumbWidth = Math.max(4, width);
        return this;
    }

    public RangeSlider format(BiFunction<Float, Float, ?> formatter) {
        this.labelFormatter = formatter;
        return this;
    }

    public RangeSlider formatInt(BiFunction<Integer, Integer, ?> formatter) {
        this.labelFormatter = formatter != null
                ? (lo, hi) -> formatter.apply(Math.round(lo), Math.round(hi))
                : null;
        return this;
    }

    public RangeSlider rangeFillColor(int argb) {
        this.rangeFillColor = argb;
        return this;
    }

    public RangeSlider textColor(int argb) {
        this.textColor = argb;
        return this;
    }

    public RangeSlider onChange(BiConsumer<Float, Float> onChange) {
        this.onChange = onChange;
        return this;
    }

    public float lowValue() {
        float raw = lowIntState != null
                ? (lowIntState.get() != null ? lowIntState.get() : min)
                : (lowFloatState.get() != null ? lowFloatState.get() : min);
        return clampAndSnap(raw);
    }

    public float highValue() {
        float raw = highIntState != null
                ? (highIntState.get() != null ? highIntState.get() : max)
                : (highFloatState.get() != null ? highFloatState.get() : max);
        return Math.max(lowValue(), clampAndSnap(raw));
    }

    public void setRange(float low, float high) {
        float snappedLow = clampAndSnap(low);
        float snappedHigh = clampAndSnap(high);
        if (snappedLow > snappedHigh) {
            if (activeHandle == ActiveHandle.LOW) {
                snappedLow = snappedHigh;
            } else {
                snappedHigh = snappedLow;
            }
        }
        boolean changed = false;
        if (lowIntState != null) {
            int li = Math.round(snappedLow);
            int hi = Math.round(snappedHigh);
            if (!Objects.equals(lowIntState.peek(), li)) {
                lowIntState.set(li);
                changed = true;
            }
            if (!Objects.equals(highIntState.peek(), hi)) {
                highIntState.set(hi);
                changed = true;
            }
            if (changed && onChange != null) onChange.accept((float) li, (float) hi);
        } else {
            Float prevL = lowFloatState.peek();
            Float prevH = highFloatState.peek();
            if (prevL == null || Math.abs(prevL - snappedLow) > 1e-6f) {
                lowFloatState.set(snappedLow);
                changed = true;
            }
            if (prevH == null || Math.abs(prevH - snappedHigh) > 1e-6f) {
                highFloatState.set(snappedHigh);
                changed = true;
            }
            if (changed && onChange != null) onChange.accept(snappedLow, snappedHigh);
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

    private float ratioOf(float v) {
        if (max <= min) return 0f;
        return Math.max(0f, Math.min(1f, (v - min) / (max - min)));
    }

    private int thumbXFor(float v) {
        int travel = Math.max(0, globalRect.width() - thumbWidth);
        return globalRect.x() + Math.round(ratioOf(v) * travel);
    }

    private float valueFromMouseX(double mouseX) {
        int trackW = Math.max(1, globalRect.width() - thumbWidth);
        double rel = (mouseX - (globalRect.x() + thumbWidth / 2.0)) / trackW;
        float ratio = (float) Math.max(0.0, Math.min(1.0, rel));
        return min + ratio * (max - min);
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int w = fixedWidth != null ? fixedWidth : (constraints.hasBoundedWidth() ? Math.min(140, constraints.maxW()) : 140);
        int h = fixedHeight != null ? fixedHeight : 16;
        return new Size(w, h);
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        return isEffectivelyEnabled() ? UICursor.POINTER : UICursor.NOT_ALLOWED;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        boolean active = isEffectivelyEnabled();
        boolean hovered = active && (activeHandle != ActiveHandle.NONE || (root != null && root.hoveredElement() == this));
        int tint = effectiveTint();

        // 1. Track background (steady, no hover highlight)
        if (!canvas.drawThemed(ThemeSlot.SLIDER_TRACK, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tint)) {
            canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBg());
            canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBorder());
        }

        float lo = lowValue();
        float hi = highValue();
        int lowX = thumbXFor(lo);
        int highX = thumbXFor(hi);

        // 2. Highlighted active range bar between low and high handles
        int barX = lowX + thumbWidth / 2;
        int barW = Math.max(0, (highX + thumbWidth / 2) - barX);
        if (barW > 0) {
            int fill = rangeFillColor != null ? rangeFillColor : ((t.progressFill() & 0x00FFFFFF) | 0x66000000);
            canvas.fillRect(barX, globalRect.y() + 2, barW, Math.max(0, globalRect.height() - 4), fill);
        }

        // 3. Low & High handles
        drawHandle(canvas, lowX, active, hovered && (activeHandle == ActiveHandle.LOW || activeHandle == ActiveHandle.NONE), tint);
        drawHandle(canvas, highX, active, hovered && (activeHandle == ActiveHandle.HIGH || activeHandle == ActiveHandle.NONE), tint);

        // 4. Centered label overlay
        if (labelFormatter != null) {
            Object label = labelFormatter.apply(lo, hi);
            if (label != null) {
                int tc = textColor != null ? textColor : (active ? t.buttonText() : t.buttonDisabledText());
                int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
                if (label instanceof String s) {
                    if (!s.isEmpty()) {
                        int tw = canvas.measureTextWidth(s);
                        canvas.drawText(s, globalRect.x() + (globalRect.width() - tw) / 2, ty, tc, true);
                    }
                } else {
                    int tw = canvas.measureRichTextWidth(label);
                    canvas.drawRichText(label, globalRect.x() + (globalRect.width() - tw) / 2, ty, tc, true);
                }
            }
        }
    }

    private void drawHandle(IUICanvas canvas, int x, boolean active, boolean highlight, int tint) {
        var t = canvas.theme();
        String slot = !active
                ? ThemeSlot.ICON_BUTTON_DISABLED
                : (highlight ? ThemeSlot.SLIDER_HANDLE_HOVER : ThemeSlot.SLIDER_HANDLE);
        if (!canvas.drawThemed(slot, x, globalRect.y(), thumbWidth, globalRect.height(), tint)) {
            int bg = !active ? t.buttonDisabledBg() : (highlight ? t.buttonHoverBg() : t.buttonBg());
            canvas.drawBevelPanel(x, globalRect.y(), thumbWidth, globalRect.height(), bg, t.panelLight(), t.panelDark(), t.panelBorder());
        }
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (!isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.MouseDown || event instanceof IUIEvent.MouseDrag) {
                event.consume();
            }
            return;
        }
        switch (event) {
            case IUIEvent.MouseDown down -> {
                if (down.button() == 0) {
                    float lo = lowValue();
                    float hi = highValue();
                    double lowCenter = thumbXFor(lo) + thumbWidth / 2.0;
                    double highCenter = thumbXFor(hi) + thumbWidth / 2.0;
                    double dLow = Math.abs(down.mouseX() - lowCenter);
                    double dHigh = Math.abs(down.mouseX() - highCenter);
                    if (dLow < dHigh || (dLow == dHigh && down.mouseX() < lowCenter)) {
                        activeHandle = ActiveHandle.LOW;
                        setRange(valueFromMouseX(down.mouseX()), hi);
                    } else {
                        activeHandle = ActiveHandle.HIGH;
                        setRange(lo, valueFromMouseX(down.mouseX()));
                    }
                    if (root != null) root.playClickSound();
                    down.consume();
                }
            }
            case IUIEvent.MouseDrag drag -> {
                if (activeHandle != ActiveHandle.NONE) {
                    float v = valueFromMouseX(drag.mouseX());
                    if (activeHandle == ActiveHandle.LOW) {
                        setRange(v, highValue());
                    } else {
                        setRange(lowValue(), v);
                    }
                    drag.consume();
                }
            }
            case IUIEvent.MouseUp up -> {
                if (activeHandle != ActiveHandle.NONE) {
                    activeHandle = ActiveHandle.NONE;
                    up.consume();
                }
            }
            default -> super.onEvent(event);
        }
    }
}
