package xyz.eaker.etuilib.widget;

import xyz.eaker.etuilib.core.Align;
import xyz.eaker.etuilib.core.Constraints;
import xyz.eaker.etuilib.core.Reactive;
import xyz.eaker.etuilib.core.Size;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.render.IUICanvas;

import java.util.List;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class Label extends UIElement {

    private Supplier<String> textSupplier;
    private Supplier<?> richTextSupplier;
    private IntSupplier colorSupplier;
    private Boolean shadowOverride;
    private boolean wrap = false;
    private int lineGap = 2;
    private Align textAlign = Align.START;
    private Reactive.Effect textEffect;
    private Object lastTrackedContent;
    private List<?> cachedWrappedLines = List.of();

    public Label(String text) {
        this(() -> text);
    }

    public Label(Supplier<String> textSupplier) {
        this.textSupplier = textSupplier;
        hitTestable(false);
    }

    public static Label ofRich(Object richText) {
        Label l = new Label("");
        l.richText(richText);
        return l;
    }

    public static Label ofRich(Supplier<?> richTextSupplier) {
        Label l = new Label("");
        l.richText(richTextSupplier);
        return l;
    }

    public Label text(String text) {
        this.richTextSupplier = null;
        this.textSupplier = () -> text;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Label text(Supplier<String> supplier) {
        this.richTextSupplier = null;
        this.textSupplier = supplier;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Label richText(Object component) {
        this.textSupplier = null;
        this.richTextSupplier = () -> component;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Label richText(Supplier<?> supplier) {
        this.textSupplier = null;
        this.richTextSupplier = supplier;
        rebindTextEffect();
        markLayoutDirty();
        return this;
    }

    public Label wrap(boolean wrap) {
        if (this.wrap != wrap) {
            this.wrap = wrap;
            markLayoutDirty();
        }
        return this;
    }

    public Label lineGap(int lineGap) {
        this.lineGap = Math.max(0, lineGap);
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
        lastTrackedContent = null;
    }

    private void rebindTextEffect() {
        if (textEffect != null) {
            textEffect.dispose();
            textEffect = null;
        }
        lastTrackedContent = null;
        if (root == null || (textSupplier == null && richTextSupplier == null)) return;
        textEffect = Reactive.effect(() -> {
            Object now = currentContent();
            if (lastTrackedContent != null && !Objects.equals(lastTrackedContent, now)) {
                if (fixedWidth == null || fixedHeight == null || wrap) {
                    markLayoutDirty();
                }
            }
            lastTrackedContent = now;
        });
    }

    public Label color(int argb) {
        this.colorSupplier = () -> argb;
        return this;
    }

    public Label color(IntSupplier supplier) {
        this.colorSupplier = supplier;
        return this;
    }

    public Label shadow(boolean shadow) {
        this.shadowOverride = shadow;
        return this;
    }

    public Label textAlign(Align align) {
        this.textAlign = align != null ? align : Align.START;
        return this;
    }

    public Align textAlign() {
        return textAlign;
    }

    public Object currentContent() {
        if (richTextSupplier != null) {
            return richTextSupplier.get();
        }
        String s = textSupplier != null ? textSupplier.get() : "";
        return s != null ? s : "";
    }

    public String currentText() {
        Object content = currentContent();
        return content != null ? content.toString() : "";
    }

    public List<?> wrappedLines() {
        return cachedWrappedLines;
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        Object content = currentContent();
        int lineH = root != null ? root.fontHeight() : 9;

        if (wrap) {
            Constraints inner = constraints.deflate(padding);
            int maxW = fixedWidth != null
                    ? Math.max(1, fixedWidth - padding.horizontal())
                    : (inner.hasBoundedWidth() ? Math.max(1, inner.maxW()) : Constraints.UNBOUNDED);
            if (maxW < Constraints.UNBOUNDED) {
                List<?> lines = root != null
                        ? root.splitRichText(content, maxW)
                        : List.of(currentText());
                this.cachedWrappedLines = lines;
                int widest = 0;
                for (Object line : lines) {
                    int lw = measureWidth(line);
                    widest = Math.max(widest, lw);
                }
                int totalH = lines.isEmpty()
                        ? lineH
                        : lines.size() * lineH + Math.max(0, lines.size() - 1) * lineGap;
                return new Size(widest + padding.horizontal(), totalH + padding.vertical());
            }
        }

        this.cachedWrappedLines = List.of();
        int textW = measureWidth(content);
        return new Size(textW + padding.horizontal(), lineH + padding.vertical());
    }

    private int measureWidth(Object content) {
        if (content == null) return 0;
        if (root != null) {
            return content instanceof String s ? root.measureTextWidth(s) : root.measureRichTextWidth(content);
        }
        return content.toString().length() * 6;
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        int color = colorSupplier != null ? colorSupplier.getAsInt() : canvas.theme().textPrimary();
        int innerX = globalRect.x() + padding.left();
        int innerW = Math.max(0, globalRect.width() - padding.horizontal());
        int y = globalRect.y() + padding.top();

        if (wrap) {
            int maxW = Math.max(1, innerW);
            List<?> lines = !cachedWrappedLines.isEmpty()
                    ? cachedWrappedLines
                    : canvas.splitRichText(currentContent(), maxW);
            int lineH = canvas.fontHeight();
            for (int i = 0; i < lines.size(); i++) {
                Object line = lines.get(i);
                drawLine(canvas, line, alignedX(canvas, line, innerX, innerW), y + i * (lineH + lineGap), color);
            }
            return;
        }

        Object content = currentContent();
        drawLine(canvas, content, alignedX(canvas, content, innerX, innerW), y, color);
    }

    private int alignedX(IUICanvas canvas, Object line, int innerX, int innerW) {
        if (textAlign == Align.START || textAlign == Align.STRETCH || line == null) {
            return innerX;
        }
        int lineW = line instanceof String s ? canvas.measureTextWidth(s) : canvas.measureRichTextWidth(line);
        return switch (textAlign) {
            case CENTER -> innerX + Math.max(0, (innerW - lineW) / 2);
            case END -> innerX + Math.max(0, innerW - lineW);
            default -> innerX;
        };
    }

    private void drawLine(IUICanvas canvas, Object line, int x, int y, int color) {
        if (line == null) return;
        boolean drawShadow = shadowOverride != null ? shadowOverride : canvas.theme().panelTextShadow();
        if (line instanceof String s) {
            canvas.drawText(s, x, y, color, drawShadow);
        } else {
            canvas.drawRichText(line, x, y, color, drawShadow);
        }
    }
}
