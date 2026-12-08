package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.render.ThemeSlot;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Self-drawn Minecraft-style text input (ModularUI / LDLib2 approach) supporting:
 * <ul>
 *   <li>Caret positioning, mouse click-to-place & drag selection</li>
 *   <li>Left/Right/Home/End navigation, Shift selection, Ctrl/Cmd word jump</li>
 *   <li>Backspace/Delete, Ctrl/Cmd+A (select all), C (copy), X (cut), V (paste)</li>
 *   <li>Horizontal pixel scrolling following the caret & 500ms blinking beam cursor</li>
 *   <li>Theme texture ({@link ThemeSlot#INPUT} / {@link ThemeSlot#INPUT_FOCUS}), validator, and reactive {@link State}</li>
 * </ul>
 */
public class TextField extends UIElement {

    // GLFW key & modifier constants
    private static final int KEY_A = 65;
    private static final int KEY_C = 67;
    private static final int KEY_V = 86;
    private static final int KEY_X = 88;
    private static final int KEY_ESCAPE = 256;
    private static final int KEY_ENTER = 257;
    private static final int KEY_BACKSPACE = 259;
    private static final int KEY_DELETE = 261;
    private static final int KEY_RIGHT = 262;
    private static final int KEY_LEFT = 263;
    private static final int KEY_HOME = 268;
    private static final int KEY_END = 269;
    private static final int KEY_KP_ENTER = 335;

    private static final int MOD_SHIFT = 1;
    private static final int MOD_CONTROL = 2;
    private static final int MOD_SUPER = 8; // macOS Command key

    private int resolvedInnerPadX() {
        return (root != null ? root.theme() : xyz.eaker.etlib.ui.render.UITheme.global()).inputPadding();
    }

    private final State<String> textState;
    private Predicate<String> validator = s -> true;
    private Consumer<String> onSubmit;
    private Consumer<String> onBlur;
    private boolean submitOnBlur = false;
    private Runnable onCancel;
    private String lastCommittedText;
    private boolean suppressNextBlurSubmit = false;
    private String placeholder = "";
    private Object richPlaceholder;
    private boolean clearOnRightClick = true;
    private int maxLength = 64;
    private int selectionColor = 0x802F72A8;
    private Supplier<Integer> borderColorOverride;

    private int cursorPos;
    private int selectionAnchor;
    private int scrollX = 0;
    private long lastBlinkResetMs = System.currentTimeMillis();

    public TextField(State<String> textState) {
        this.textState = textState;
        String initial = safeText();
        this.lastCommittedText = initial;
        this.cursorPos = initial.length();
        this.selectionAnchor = this.cursorPos;
        focusable(true);
        height(16);
    }

    public TextField maxLength(int maxLength) {
        this.maxLength = Math.max(1, maxLength);
        return this;
    }

    public TextField placeholder(String placeholder) {
        this.richPlaceholder = null;
        this.placeholder = placeholder != null ? placeholder : "";
        return this;
    }

    public TextField richPlaceholder(Object component) {
        this.richPlaceholder = component;
        return this;
    }

    public TextField clearOnRightClick(boolean clearOnRightClick) {
        this.clearOnRightClick = clearOnRightClick;
        return this;
    }

    public TextField selectionColor(int argb) {
        this.selectionColor = argb;
        return this;
    }

    /**
     * Optional dynamic outer border highlight (e.g. gold {@code 0xFFFFFF00} when JEI inventory search is active).
     * Returning {@code null} falls back to the default theme input border.
     */
    public TextField borderColor(Integer argb) {
        this.borderColorOverride = argb != null ? () -> argb : null;
        return this;
    }

    public TextField borderColor(Supplier<Integer> colorSupplier) {
        this.borderColorOverride = colorSupplier;
        return this;
    }

    public TextField validator(Predicate<String> validator) {
        this.validator = validator != null ? validator : s -> true;
        return this;
    }

    public TextField numericOnly() {
        return validator(s -> s.isEmpty() || s.matches("\\d+"));
    }

    public TextField onSubmit(Consumer<String> onSubmit) {
        this.onSubmit = onSubmit;
        return this;
    }

    /**
     * Registers a callback invoked whenever this field loses focus (including normal focus changes,
     * Escape cancellation, and {@link xyz.eaker.etlib.ui.core.UIRoot#dispose()}).
     */
    public TextField onBlur(Consumer<String> onBlur) {
        this.onBlur = onBlur;
        return this;
    }

    /**
     * Enables automatic submission via {@link #onSubmit(Consumer)} on normal focus loss (clicking
     * another widget, Tab navigation, or clicking empty space) when the text passes {@link #validator(Predicate)}
     * and has changed since focus was gained or last submitted.
     *
     * <p>Skipped on Escape cancellation and on {@link xyz.eaker.etlib.ui.core.UIRoot#dispose()}.
     */
    public TextField submitOnBlur(boolean submitOnBlur) {
        this.submitOnBlur = submitOnBlur;
        return this;
    }

    public TextField submitOnBlur() {
        return submitOnBlur(true);
    }

    public TextField onCancel(Runnable onCancel) {
        this.onCancel = onCancel;
        return this;
    }

    public State<String> textState() {
        return textState;
    }

    public int cursorPos() {
        clampCaret(safeText().length());
        return cursorPos;
    }

    public boolean hasSelection() {
        clampCaret(safeText().length());
        return cursorPos != selectionAnchor;
    }

    public String selectedText() {
        String text = safeText();
        clampCaret(text.length());
        if (cursorPos == selectionAnchor) return "";
        return text.substring(Math.min(cursorPos, selectionAnchor), Math.max(cursorPos, selectionAnchor));
    }

    public void selectAll() {
        String text = safeText();
        this.selectionAnchor = 0;
        this.cursorPos = text.length();
        resetBlink();
        ensureCaretVisible(text);
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int w = constraints.hasBoundedWidth() ? constraints.maxW() : 80;
        return new Size(w, 16);
    }

    @Override
    public UICursor resolvedCursor() {
        if (cursor != null) return cursor;
        return isEffectivelyEnabled() ? UICursor.IBEAM : UICursor.NOT_ALLOWED;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        boolean focused = isEffectivelyEnabled() && root != null && root.focusedElement() == this;
        String slotKey = focused ? ThemeSlot.INPUT_FOCUS : ThemeSlot.INPUT;
        if (!canvas.drawThemed(slotKey, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), effectiveTint())) {
            canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBg());
            canvas.drawBorder(
                    globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(),
                    focused ? t.inputFocusBorder() : t.inputBorder()
            );
        }
        if (borderColorOverride != null) {
            Integer override = borderColorOverride.get();
            if (override != null) {
                canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), override);
            }
        }

        String text = safeText();
        clampCaret(text.length());
        ensureCaretVisible(text);

        boolean showingPlaceholder = text.isEmpty() && !focused && (richPlaceholder != null || !placeholder.isEmpty());
        String display = showingPlaceholder ? placeholder : text;
        int color = showingPlaceholder ? t.inputPlaceholder() : t.inputText();

        int padX = t.inputPadding();
        int innerX = globalRect.x() + padX;
        int innerW = Math.max(0, globalRect.width() - padX * 2);
        int drawX = innerX - (showingPlaceholder ? 0 : scrollX);
        int drawY = globalRect.y() + Math.max(1, (globalRect.height() - canvas.fontHeight()) / 2);

        canvas.pushScissor(new Rect(
                globalRect.x() + 2,
                globalRect.y() + 1,
                Math.max(0, globalRect.width() - 4),
                Math.max(0, globalRect.height() - 2)
        ));

        // 1. Selection highlight rectangle
        if (focused && !showingPlaceholder && cursorPos != selectionAnchor) {
            int s0 = Math.min(cursorPos, selectionAnchor);
            int s1 = Math.max(cursorPos, selectionAnchor);
            int sx0 = drawX + canvas.measureTextWidth(text.substring(0, s0));
            int sx1 = drawX + canvas.measureTextWidth(text.substring(0, s1));
            canvas.fillRect(sx0, drawY - 1, Math.max(1, sx1 - sx0), canvas.fontHeight() + 1, selectionColor);
        }

        // 2. Text / placeholder
        if (showingPlaceholder && richPlaceholder != null) {
            canvas.drawRichText(richPlaceholder, drawX, drawY, color, false);
        } else {
            canvas.drawText(display, drawX, drawY, color, false);
        }

        // 3. Blinking beam caret (500ms period)
        if (focused && ((System.currentTimeMillis() - lastBlinkResetMs) / 500L) % 2L == 0L) {
            int caretX = drawX + canvas.measureTextWidth(text.substring(0, cursorPos));
            if (caretX >= globalRect.x() + 2 && caretX <= innerX + innerW + 1) {
                canvas.fillRect(caretX, drawY - 1, 1, canvas.fontHeight() + 1, t.inputText());
            }
        }

        canvas.popScissor();
    }

    @Override
    public void onEvent(IUIEvent event) {
        if (event instanceof IUIEvent.FocusGained) {
            this.suppressNextBlurSubmit = false;
            this.lastCommittedText = safeText();
            resetBlink();
            return;
        }
        if (event instanceof IUIEvent.FocusLost lost) {
            this.selectionAnchor = this.cursorPos;
            boolean suppressed = this.suppressNextBlurSubmit;
            this.suppressNextBlurSubmit = false;
            String text = safeText();
            if (onBlur != null) {
                onBlur.accept(text);
            }
            if (submitOnBlur
                    && isEffectivelyEnabled()
                    && lost.reason() == IUIEvent.FocusLostReason.NORMAL
                    && !suppressed
                    && onSubmit != null
                    && validator.test(text)
                    && !text.equals(lastCommittedText)) {
                lastCommittedText = text;
                onSubmit.accept(text);
            }
            return;
        }
        if (!isEffectivelyEnabled()) {
            if (event instanceof IUIEvent.MouseDown || event instanceof IUIEvent.KeyDown || event instanceof IUIEvent.CharTyped) {
                event.consume();
            }
            return;
        }
        switch (event) {
            case IUIEvent.MouseDown down -> {
                if (down.button() == 1 && clearOnRightClick) {
                    if (validator.test("")) {
                        textState.set("");
                        cursorPos = 0;
                        selectionAnchor = 0;
                        scrollX = 0;
                        resetBlink();
                    }
                } else if (down.button() == 0) {
                    int idx = resolveCharIndexAtX(down.mouseX());
                    cursorPos = idx;
                    selectionAnchor = idx;
                    resetBlink();
                }
                down.consume();
            }
            case IUIEvent.MouseDrag drag -> {
                if (drag.button() == 0) {
                    cursorPos = resolveCharIndexAtX(drag.mouseX());
                    resetBlink();
                    ensureCaretVisible(safeText());
                    drag.consume();
                }
            }
            case IUIEvent.CharTyped ch -> {
                if (ch.codePoint() >= 32 && ch.codePoint() != 127) {
                    insertString(String.valueOf(ch.codePoint()));
                    ch.consume();
                }
            }
            case IUIEvent.KeyDown key -> {
                if (handleKeyDown(key.keyCode(), key.modifiers())) {
                    key.consume();
                }
            }
            default -> super.onEvent(event);
        }
    }

    private boolean handleKeyDown(int keyCode, int modifiers) {
        String text = safeText();
        clampCaret(text.length());
        boolean shift = (modifiers & MOD_SHIFT) != 0;
        boolean ctrl = (modifiers & (MOD_CONTROL | MOD_SUPER)) != 0;

        if (ctrl) {
            switch (keyCode) {
                case KEY_A -> {
                    selectAll();
                    return true;
                }
                case KEY_C -> {
                    if (hasSelection() && root != null) {
                        root.setClipboardText(selectedText());
                    }
                    return true;
                }
                case KEY_X -> {
                    if (hasSelection()) {
                        if (root != null) {
                            root.setClipboardText(selectedText());
                        }
                        deleteSelection();
                    }
                    return true;
                }
                case KEY_V -> {
                    if (root != null) {
                        String clip = sanitizeSingleLine(root.getClipboardText());
                        if (!clip.isEmpty()) {
                            insertString(clip);
                        }
                    }
                    return true;
                }
                default -> {}
            }
        }

        switch (keyCode) {
            case KEY_LEFT -> {
                if (!shift && hasSelection()) {
                    moveCaret(Math.min(cursorPos, selectionAnchor), false);
                } else {
                    int next = ctrl ? findPrevWordBoundary(text, cursorPos) : Math.max(0, cursorPos - 1);
                    moveCaret(next, shift);
                }
                return true;
            }
            case KEY_RIGHT -> {
                if (!shift && hasSelection()) {
                    moveCaret(Math.max(cursorPos, selectionAnchor), false);
                } else {
                    int next = ctrl ? findNextWordBoundary(text, cursorPos) : Math.min(text.length(), cursorPos + 1);
                    moveCaret(next, shift);
                }
                return true;
            }
            case KEY_HOME -> {
                moveCaret(0, shift);
                return true;
            }
            case KEY_END -> {
                moveCaret(text.length(), shift);
                return true;
            }
            case KEY_BACKSPACE -> {
                if (hasSelection()) {
                    deleteSelection();
                } else if (cursorPos > 0) {
                    int delStart = ctrl ? findPrevWordBoundary(text, cursorPos) : cursorPos - 1;
                    applyEdit(text.substring(0, delStart) + text.substring(cursorPos), delStart);
                }
                return true;
            }
            case KEY_DELETE -> {
                if (hasSelection()) {
                    deleteSelection();
                } else if (cursorPos < text.length()) {
                    int delEnd = ctrl ? findNextWordBoundary(text, cursorPos) : cursorPos + 1;
                    applyEdit(text.substring(0, cursorPos) + text.substring(delEnd), cursorPos);
                }
                return true;
            }
            case KEY_ENTER, KEY_KP_ENTER -> {
                lastCommittedText = text;
                if (onSubmit != null) {
                    onSubmit.accept(text);
                }
                return true;
            }
            case KEY_ESCAPE -> {
                if (onCancel != null) {
                    onCancel.run();
                }
                suppressNextBlurSubmit = true;
                if (root != null) {
                    root.setFocused(null);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void insertString(String toInsert) {
        String text = safeText();
        clampCaret(text.length());
        int start = Math.min(cursorPos, selectionAnchor);
        int end = Math.max(cursorPos, selectionAnchor);
        int available = maxLength - (text.length() - (end - start));
        if (available <= 0) return;

        String clipped = toInsert.length() > available ? toInsert.substring(0, available) : toInsert;
        String candidate = text.substring(0, start) + clipped + text.substring(end);
        applyEdit(candidate, start + clipped.length());
    }

    private void deleteSelection() {
        String text = safeText();
        clampCaret(text.length());
        int start = Math.min(cursorPos, selectionAnchor);
        int end = Math.max(cursorPos, selectionAnchor);
        if (start == end) return;
        applyEdit(text.substring(0, start) + text.substring(end), start);
    }

    private void applyEdit(String candidate, int nextCaret) {
        if (candidate.length() > maxLength || !validator.test(candidate)) {
            return;
        }
        textState.set(candidate);
        this.cursorPos = Math.max(0, Math.min(nextCaret, candidate.length()));
        this.selectionAnchor = this.cursorPos;
        resetBlink();
        ensureCaretVisible(candidate);
    }

    private void moveCaret(int pos, boolean keepSelection) {
        String text = safeText();
        this.cursorPos = Math.max(0, Math.min(pos, text.length()));
        if (!keepSelection) {
            this.selectionAnchor = this.cursorPos;
        }
        resetBlink();
        ensureCaretVisible(text);
    }

    private int resolveCharIndexAtX(double mouseX) {
        String text = safeText();
        if (text.isEmpty()) return 0;
        double relX = mouseX - (globalRect.x() + resolvedInnerPadX()) + scrollX;
        if (relX <= 0) return 0;

        int prevW = 0;
        for (int i = 1; i <= text.length(); i++) {
            int w = measureWidth(text.substring(0, i));
            if (relX < (prevW + w) / 2.0) {
                return i - 1;
            }
            prevW = w;
        }
        return text.length();
    }

    private void ensureCaretVisible(String text) {
        int innerW = Math.max(0, globalRect.width() - resolvedInnerPadX() * 2);
        if (innerW <= 0) return;
        int totalW = measureWidth(text);
        if (totalW <= innerW) {
            scrollX = 0;
            return;
        }
        int caretW = measureWidth(text.substring(0, Math.min(cursorPos, text.length())));
        if (caretW - scrollX > innerW) {
            scrollX = caretW - innerW;
        } else if (caretW - scrollX < 0) {
            scrollX = caretW;
        }
        scrollX = Math.max(0, Math.min(scrollX, Math.max(0, totalW - innerW)));
    }

    private int measureWidth(String s) {
        if (s == null || s.isEmpty()) return 0;
        return root != null ? root.measureTextWidth(s) : s.length() * 6;
    }

    private void clampCaret(int len) {
        if (cursorPos > len) cursorPos = len;
        if (cursorPos < 0) cursorPos = 0;
        if (selectionAnchor > len) selectionAnchor = len;
        if (selectionAnchor < 0) selectionAnchor = 0;
    }

    private String safeText() {
        String s = textState.peek();
        return s != null ? s : "";
    }

    private void resetBlink() {
        this.lastBlinkResetMs = System.currentTimeMillis();
    }

    private static int findPrevWordBoundary(String text, int from) {
        int i = Math.max(0, from);
        while (i > 0 && Character.isWhitespace(text.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) i--;
        return i;
    }

    private static int findNextWordBoundary(String text, int from) {
        int len = text.length();
        int i = Math.min(len, from);
        while (i < len && !Character.isWhitespace(text.charAt(i))) i++;
        while (i < len && Character.isWhitespace(text.charAt(i))) i++;
        return i;
    }

    private static String sanitizeSingleLine(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 32 && c != 127) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
