package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Align;
import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.OverlayEntry;
import xyz.eaker.etlib.ui.core.PopoverPlacement;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.IUIEvent;
import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.layout.Row;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Color swatch button with an anchored HSV + Hex {@link OverlayStack} color picker popover.
 * Supports RGB (default) and ARGB ({@link #withAlpha(boolean)}) integer color states without AWT dependencies.
 */
public class ColorPicker extends UIElement {

    private final State<Integer> colorState;
    private boolean withAlpha = false;
    private boolean showHexLabel = true;
    private Consumer<Integer> onChange;
    private OverlayEntry activePopup;

    public ColorPicker(State<Integer> colorState) {
        this.colorState = Objects.requireNonNull(colorState, "colorState must not be null");
        focusable(true);
        size(72, 16);
    }

    public ColorPicker withAlpha(boolean withAlpha) {
        this.withAlpha = withAlpha;
        return this;
    }

    public ColorPicker showHexLabel(boolean show) {
        this.showHexLabel = show;
        markLayoutDirty();
        return this;
    }

    public ColorPicker onChange(Consumer<Integer> onChange) {
        this.onChange = onChange;
        return this;
    }

    public int currentColor() {
        Integer v = colorState.get();
        int raw = v != null ? v : 0xFFFFFFFF;
        return withAlpha ? raw : (raw | 0xFF000000);
    }

    public boolean isOpen() {
        return activePopup != null;
    }

    public void close() {
        if (activePopup != null && root != null) {
            OverlayEntry entry = activePopup;
            activePopup = null;
            root.overlays().remove(entry);
        } else {
            activePopup = null;
        }
    }

    public void open() {
        if (root == null || !isEffectivelyEnabled()) return;
        if (activePopup != null) {
            close();
            return;
        }

        int init = currentColor();
        float[] hsv = rgbToHsv((init >> 16) & 0xFF, (init >> 8) & 0xFF, init & 0xFF);
        State<Float> hue = State.of(hsv[0]);
        State<Float> sat = State.of(hsv[1]);
        State<Float> val = State.of(hsv[2]);
        State<Integer> alpha = State.of(withAlpha ? ((init >>> 24) & 0xFF) : 255);
        State<String> hexState = State.of(formatHex(init, withAlpha));
        boolean[] syncingHex = {false};

        Runnable commitFromHsv = () -> {
            int rgb = hsvToRgb(hue.peek(), sat.peek(), val.peek());
            int a = withAlpha ? alpha.peek() : 255;
            int argb = (a << 24) | (rgb & 0x00FFFFFF);
            int stored = withAlpha ? argb : (rgb & 0x00FFFFFF);
            if (!Objects.equals(colorState.peek(), stored)) {
                colorState.set(stored);
                if (onChange != null) onChange.accept(stored);
            }
            if (!syncingHex[0]) {
                syncingHex[0] = true;
                hexState.set(formatHex(argb, withAlpha));
                syncingHex[0] = false;
            }
        };

        SVSquare svSquare = new SVSquare(hue, sat, val, commitFromHsv);
        HueBar hueBar = new HueBar(hue, commitFromHsv);

        Row topRow = new Row().gap(4);
        topRow.addChild(svSquare);
        topRow.addChild(hueBar);
        if (withAlpha) {
            topRow.addChild(new AlphaBar(hue, sat, val, alpha, commitFromHsv));
        }

        UIElement preview = new UIElement().size(16, 16).background((canvas, r) -> {
            canvas.drawBorder(r.x(), r.y(), r.width(), r.height(), 0xFF000000);
            canvas.fillRect(r.x() + 1, r.y() + 1, Math.max(0, r.width() - 2), Math.max(0, r.height() - 2), currentColor());
        });

        TextField hexField = new TextField(hexState)
                .maxLength(withAlpha ? 9 : 7)
                .validator(s -> s.isEmpty() || s.matches("#?[0-9a-fA-F]{0," + (withAlpha ? 8 : 6) + "}"))
                .onSubmit(str -> applyHexString(str, hue, sat, val, alpha, commitFromHsv));
        hexField.width(withAlpha ? 72 : 60);

        hexState.subscribe(str -> {
            if (!syncingHex[0]) {
                syncingHex[0] = true;
                applyHexString(str, hue, sat, val, alpha, commitFromHsv);
                syncingHex[0] = false;
            }
        });

        Row bottomRow = new Row().alignCross(Align.CENTER).gap(4);
        bottomRow.addChildren(preview, hexField);

        Column popup = new Column().gap(4);
        popup.padding(5).background(IDrawable.standardPanel());
        popup.addChildren(topRow, bottomRow);

        this.activePopup = root.openPopover(
                this,
                PopoverPlacement.BOTTOM,
                2,
                popup,
                false,
                () -> this.activePopup = null
        );
    }

    private void applyHexString(
            String raw,
            State<Float> hue,
            State<Float> sat,
            State<Float> val,
            State<Integer> alpha,
            Runnable commitFromHsv
    ) {
        if (raw == null) return;
        String clean = raw.startsWith("#") ? raw.substring(1) : raw;
        int expectedLen = withAlpha ? 8 : 6;
        if (clean.length() != expectedLen) return;
        try {
            long parsed = Long.parseLong(clean, 16);
            int a = withAlpha ? (int) ((parsed >>> 24) & 0xFF) : 255;
            int r = (int) ((parsed >> 16) & 0xFF);
            int g = (int) ((parsed >> 8) & 0xFF);
            int b = (int) (parsed & 0xFF);
            float[] nextHsv = rgbToHsv(r, g, b);
            hue.set(nextHsv[0]);
            sat.set(nextHsv[1]);
            val.set(nextHsv[2]);
            alpha.set(a);
            commitFromHsv.run();
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    protected void onUnmount() {
        close();
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int defaultW = showHexLabel ? (withAlpha ? 82 : 72) : 18;
        int w = fixedWidth != null ? fixedWidth : defaultW;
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
        boolean hovered = active && (isOpen() || (root != null && root.hoveredElement() == this));
        int color = currentColor();

        canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), t.inputBg());
        canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(),
                hovered ? t.inputFocusBorder() : t.inputBorder());

        int swatchSize = Math.max(4, globalRect.height() - 4);
        int sx = globalRect.x() + 2;
        int sy = globalRect.y() + 2;
        canvas.fillRect(sx, sy, swatchSize, swatchSize, color);
        canvas.drawBorder(sx, sy, swatchSize, swatchSize, 0xFF000000);

        if (showHexLabel) {
            String hex = formatHex(color, withAlpha);
            int tx = sx + swatchSize + 4;
            int ty = globalRect.y() + (globalRect.height() - canvas.fontHeight()) / 2;
            canvas.drawText(hex, tx, ty, active ? t.inputText() : t.buttonDisabledText(), false);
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
            open();
            click.consume();
            return;
        }
        super.onEvent(event);
    }

    public static String formatHex(int argb, boolean includeAlpha) {
        if (includeAlpha) {
            return String.format(Locale.ROOT, "#%08X", argb);
        }
        return String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
    }

    public static int hsvToRgb(float hDeg, float s, float v) {
        float h = ((hDeg % 360f) + 360f) % 360f;
        float c = v * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = v - c;
        float r1, g1, b1;
        if (h < 60f) { r1 = c; g1 = x; b1 = 0; }
        else if (h < 120f) { r1 = x; g1 = c; b1 = 0; }
        else if (h < 180f) { r1 = 0; g1 = c; b1 = x; }
        else if (h < 240f) { r1 = 0; g1 = x; b1 = c; }
        else if (h < 300f) { r1 = x; g1 = 0; b1 = c; }
        else { r1 = c; g1 = 0; b1 = x; }
        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static float[] rgbToHsv(int r, int g, int b) {
        float rf = r / 255f;
        float gf = g / 255f;
        float bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float d = max - min;
        float h = 0f;
        if (d > 1e-6f) {
            if (max == rf) {
                h = 60f * (((gf - bf) / d) % 6f);
            } else if (max == gf) {
                h = 60f * (((bf - rf) / d) + 2f);
            } else {
                h = 60f * (((rf - gf) / d) + 4f);
            }
            if (h < 0f) h += 360f;
        }
        float s = max <= 1e-6f ? 0f : d / max;
        return new float[]{h, s, max};
    }

    private static final class SVSquare extends UIElement {
        private final State<Float> hue;
        private final State<Float> sat;
        private final State<Float> val;
        private final Runnable onCommit;
        private boolean dragging = false;

        SVSquare(State<Float> hue, State<Float> sat, State<Float> val, Runnable onCommit) {
            this.hue = hue;
            this.sat = sat;
            this.val = val;
            this.onCommit = onCommit;
            size(72, 72);
        }

        @Override
        public UICursor resolvedCursor() {
            return UICursor.CROSSHAIR;
        }

        private void update(double mx, double my) {
            float s = (float) Math.max(0.0, Math.min(1.0, (mx - globalRect.x()) / Math.max(1, globalRect.width() - 1)));
            float v = (float) Math.max(0.0, Math.min(1.0, 1.0 - (my - globalRect.y()) / Math.max(1, globalRect.height() - 1)));
            sat.set(s);
            val.set(v);
            onCommit.run();
        }

        @Override
        protected void onRender(IUICanvas canvas) {
            int step = 3;
            int w = globalRect.width();
            int h = globalRect.height();
            float curH = hue.get();
            for (int dy = 0; dy < h; dy += step) {
                float v = 1f - (float) dy / Math.max(1, h - 1);
                int bh = Math.min(step, h - dy);
                for (int dx = 0; dx < w; dx += step) {
                    float s = (float) dx / Math.max(1, w - 1);
                    int bw = Math.min(step, w - dx);
                    canvas.fillRect(globalRect.x() + dx, globalRect.y() + dy, bw, bh, hsvToRgb(curH, s, v));
                }
            }
            canvas.drawBorder(globalRect.x(), globalRect.y(), w, h, 0xFF000000);
            int cx = globalRect.x() + Math.round(sat.get() * (w - 1));
            int cy = globalRect.y() + Math.round((1f - val.get()) * (h - 1));
            canvas.drawBorder(cx - 2, cy - 2, 5, 5, 0xFFFFFFFF);
        }

        @Override
        public void onEvent(IUIEvent event) {
            if (event instanceof IUIEvent.MouseDown down && down.button() == 0) {
                dragging = true;
                update(down.mouseX(), down.mouseY());
                down.consume();
            } else if (event instanceof IUIEvent.MouseDrag drag && dragging) {
                update(drag.mouseX(), drag.mouseY());
                drag.consume();
            } else if (event instanceof IUIEvent.MouseUp up && dragging) {
                dragging = false;
                up.consume();
            }
        }
    }

    private static final class HueBar extends UIElement {
        private final State<Float> hue;
        private final Runnable onCommit;
        private boolean dragging = false;

        HueBar(State<Float> hue, Runnable onCommit) {
            this.hue = hue;
            this.onCommit = onCommit;
            size(12, 72);
        }

        @Override
        public UICursor resolvedCursor() {
            return UICursor.POINTER;
        }

        private void update(double my) {
            float ratio = (float) Math.max(0.0, Math.min(1.0, (my - globalRect.y()) / Math.max(1, globalRect.height() - 1)));
            hue.set(ratio * 359.9f);
            onCommit.run();
        }

        @Override
        protected void onRender(IUICanvas canvas) {
            int w = globalRect.width();
            int h = globalRect.height();
            for (int dy = 0; dy < h; dy++) {
                float deg = ((float) dy / Math.max(1, h - 1)) * 360f;
                canvas.fillRect(globalRect.x(), globalRect.y() + dy, w, 1, hsvToRgb(deg, 1f, 1f));
            }
            canvas.drawBorder(globalRect.x(), globalRect.y(), w, h, 0xFF000000);
            int markerY = globalRect.y() + Math.round((hue.get() / 360f) * (h - 1));
            canvas.fillRect(globalRect.x(), markerY - 1, w, 3, 0xFFFFFFFF);
        }

        @Override
        public void onEvent(IUIEvent event) {
            if (event instanceof IUIEvent.MouseDown down && down.button() == 0) {
                dragging = true;
                update(down.mouseY());
                down.consume();
            } else if (event instanceof IUIEvent.MouseDrag drag && dragging) {
                update(drag.mouseY());
                drag.consume();
            } else if (event instanceof IUIEvent.MouseUp up && dragging) {
                dragging = false;
                up.consume();
            }
        }
    }

    private static final class AlphaBar extends UIElement {
        private final State<Float> hue;
        private final State<Float> sat;
        private final State<Float> val;
        private final State<Integer> alpha;
        private final Runnable onCommit;
        private boolean dragging = false;

        AlphaBar(State<Float> hue, State<Float> sat, State<Float> val, State<Integer> alpha, Runnable onCommit) {
            this.hue = hue;
            this.sat = sat;
            this.val = val;
            this.alpha = alpha;
            this.onCommit = onCommit;
            size(12, 72);
        }

        @Override
        public UICursor resolvedCursor() {
            return UICursor.POINTER;
        }

        private void update(double my) {
            float ratio = (float) Math.max(0.0, Math.min(1.0, 1.0 - (my - globalRect.y()) / Math.max(1, globalRect.height() - 1)));
            alpha.set(Math.round(ratio * 255f));
            onCommit.run();
        }

        @Override
        protected void onRender(IUICanvas canvas) {
            int w = globalRect.width();
            int h = globalRect.height();
            int rgb = hsvToRgb(hue.get(), sat.get(), val.get()) & 0x00FFFFFF;
            canvas.fillGradient(globalRect.x(), globalRect.y(), w, h, 0xFF000000 | rgb, rgb);
            canvas.drawBorder(globalRect.x(), globalRect.y(), w, h, 0xFF000000);
            int markerY = globalRect.y() + Math.round((1f - alpha.get() / 255f) * (h - 1));
            canvas.fillRect(globalRect.x(), markerY - 1, w, 3, 0xFFFFFFFF);
        }

        @Override
        public void onEvent(IUIEvent event) {
            if (event instanceof IUIEvent.MouseDown down && down.button() == 0) {
                dragging = true;
                update(down.mouseY());
                down.consume();
            } else if (event instanceof IUIEvent.MouseDrag drag && dragging) {
                update(drag.mouseY());
                drag.consume();
            } else if (event instanceof IUIEvent.MouseUp up && dragging) {
                dragging = false;
                up.consume();
            }
        }
    }
}
