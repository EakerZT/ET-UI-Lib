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
import java.util.function.Supplier;

/**
 * Boolean checkbox widget with optional plain or rich ({@code Component}) label.
 * Supports click toggle, Space/Enter keyboard toggle when focused, and disabled state.
 */
public class Checkbox extends UIElement {

    private static final int KEY_SPACE = 32;
    private static final int KEY_ENTER = 257;
    private static final int KEY_KP_ENTER = 335;

    private final State<Boolean> checkedState;
    private Supplier<?> labelSupplier;
    private int boxSize = 14;
    private int labelGap = 4;
    private Integer textColor;
    private Consumer<Boolean> onChange;

    public Checkbox(State<Boolean> checkedState) {
        this.checkedState = Objects.requireNonNull(checkedState, "checkedState must not be null");
        focusable(true);
    }

    public Checkbox(State<Boolean> checkedState, String label) {
        this(checkedState);
        if (label != null && !label.isEmpty()) {
            this.labelSupplier = () -> label;
        }
    }

    public Checkbox label(String label) {
        this.labelSupplier = (label == null || label.isEmpty()) ? null : () -> label;
        markLayoutDirty();
        return this;
    }

    public Checkbox richLabel(Object component) {
        this.labelSupplier = component != null ? () -> component : null;
        markLayoutDirty();
        return this;
    }

    public Checkbox richLabel(Supplier<?> supplier) {
        this.labelSupplier = supplier;
        markLayoutDirty();
        return this;
    }

    public Checkbox boxSize(int size) {
        this.boxSize = Math.max(8, size);
        markLayoutDirty();
        return this;
    }

    public Checkbox labelGap(int gap) {
        this.labelGap = Math.max(0, gap);
        markLayoutDirty();
        return this;
    }

    public Checkbox textColor(int argb) {
        this.textColor = argb;
        return this;
    }

    public Checkbox onChange(Consumer<Boolean> onChange) {
        this.onChange = onChange;
        return this;
    }

    public boolean isChecked() {
        Boolean v = checkedState.get();
        return v != null && v;
    }

    public void toggle() {
        boolean next = !isChecked();
        checkedState.set(next);
        if (onChange != null) {
            onChange.accept(next);
        }
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int h = Math.max(boxSize, root != null ? root.fontHeight() : 9);
        int w = boxSize;
        Object lbl = labelSupplier != null ? labelSupplier.get() : null;
        if (lbl != null) {
            int lw = root != null
                    ? (lbl instanceof String s ? root.measureTextWidth(s) : root.measureRichTextWidth(lbl))
                    : lbl.toString().length() * 6;
            if (lw > 0) {
                w += labelGap + lw;
            }
        }
        return new Size(w + padding.horizontal(), h + padding.vertical());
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
        boolean checked = isChecked();
        boolean hovered = active && root != null && root.hoveredElement() == this;
        int tint = active ? effectiveTint() : 0xFF888888;

        int bx = globalRect.x() + padding.left();
        int by = globalRect.y() + padding.top() + Math.max(0, (globalRect.height() - padding.vertical() - boxSize) / 2);

        String slotKey = checked
                ? (hovered ? ThemeSlot.CHECKBOX_CHECKED_HOVER : ThemeSlot.CHECKBOX_CHECKED)
                : (hovered ? ThemeSlot.CHECKBOX_HOVER : ThemeSlot.CHECKBOX);
        if (!canvas.drawThemed(slotKey, bx, by, boxSize, boxSize, tint)) {
            canvas.fillRect(bx, by, boxSize, boxSize, t.inputBg());
            canvas.drawBorder(bx, by, boxSize, boxSize, hovered ? t.inputFocusBorder() : t.inputBorder());
            if (checked) {
                canvas.fillRect(bx + 3, by + 3, Math.max(2, boxSize - 6), Math.max(2, boxSize - 6), t.progressFill());
            }
        }

        Object lbl = labelSupplier != null ? labelSupplier.get() : null;
        if (lbl != null) {
            int tx = bx + boxSize + labelGap;
            int ty = globalRect.y() + padding.top() + Math.max(0, (globalRect.height() - padding.vertical() - canvas.fontHeight()) / 2);
            int tc = textColor != null ? textColor : (active ? t.textPrimary() : t.buttonDisabledText());
            if (lbl instanceof String s) {
                canvas.drawText(s, tx, ty, tc, false);
            } else {
                canvas.drawRichText(lbl, tx, ty, tc, false);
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
        if (event instanceof IUIEvent.MouseDown down && down.button() == 0) {
            down.consume();
            return;
        }
        if (event instanceof IUIEvent.MouseClick click && click.button() == 0) {
            if (root != null) root.playClickSound();
            toggle();
            click.consume();
            return;
        }
        if (event instanceof IUIEvent.KeyDown key
                && (key.keyCode() == KEY_SPACE || key.keyCode() == KEY_ENTER || key.keyCode() == KEY_KP_ENTER)) {
            if (root != null) root.playClickSound();
            toggle();
            key.consume();
            return;
        }
        super.onEvent(event);
    }
}
