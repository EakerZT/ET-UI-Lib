package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IDrawable;
import xyz.eaker.etlib.ui.render.IUICanvas;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Solid-color / themed-track progress, energy, or fluid gauge widget bound to a normalized [0.0, 1.0] ratio.
 *
 * <p>For texture-based crafting/processing bars (linear UV crop or radial pie sweep),
 * use {@link ProgressBar}.
 */
public class SolidProgressBar extends UIElement {

    public enum Direction {
        LEFT_TO_RIGHT,
        RIGHT_TO_LEFT,
        BOTTOM_TO_TOP,
        TOP_TO_BOTTOM
    }

    private final Supplier<Float> progressSupplier;
    private Direction direction = Direction.LEFT_TO_RIGHT;
    private Integer fillColor;
    private Integer trackColor;
    private Integer borderColor;
    private IDrawable fillDrawable;

    public SolidProgressBar(State<Float> progressState) {
        this(Objects.requireNonNull(progressState)::get);
    }

    public SolidProgressBar(Supplier<Float> progressSupplier) {
        this.progressSupplier = Objects.requireNonNull(progressSupplier);
        size(60, 10);
    }

    public SolidProgressBar direction(Direction direction) {
        this.direction = Objects.requireNonNull(direction);
        return this;
    }

    public SolidProgressBar colors(int trackColor, int fillColor) {
        this.trackColor = trackColor;
        this.fillColor = fillColor;
        return this;
    }

    public SolidProgressBar borderColor(int borderColor) {
        this.borderColor = borderColor;
        return this;
    }

    public SolidProgressBar fillDrawable(IDrawable fillDrawable) {
        this.fillDrawable = fillDrawable;
        return this;
    }

    public float currentProgress() {
        Float v = progressSupplier.get();
        if (v == null || v.isNaN()) return 0f;
        return Math.max(0f, Math.min(1f, v));
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        int w = constraints.hasBoundedWidth() ? Math.min(60, constraints.maxW()) : 60;
        int h = constraints.hasBoundedHeight() ? Math.min(10, constraints.maxH()) : 10;
        return new Size(w, h);
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        var t = canvas.theme();
        int tc = trackColor != null ? trackColor : t.progressTrack();
        int bc = borderColor != null ? borderColor : t.panelBorder();
        int fc = fillColor != null ? fillColor : t.progressFill();

        if (background == null) {
            if (trackColor != null || borderColor != null
                    || !canvas.drawThemed(xyz.eaker.etlib.ui.render.ThemeSlot.PROGRESS_TRACK, globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), effectiveTint())) {
                canvas.fillRect(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), tc);
                canvas.drawBorder(globalRect.x(), globalRect.y(), globalRect.width(), globalRect.height(), bc);
            }
        }

        float p = currentProgress();
        if (p <= 0f) return;

        int innerX = globalRect.x() + 1;
        int innerY = globalRect.y() + 1;
        int innerW = Math.max(0, globalRect.width() - 2);
        int innerH = Math.max(0, globalRect.height() - 2);
        if (innerW == 0 || innerH == 0) return;

        Rect fillRect = switch (direction) {
            case LEFT_TO_RIGHT -> new Rect(innerX, innerY, Math.round(innerW * p), innerH);
            case RIGHT_TO_LEFT -> {
                int fw = Math.round(innerW * p);
                yield new Rect(innerX + innerW - fw, innerY, fw, innerH);
            }
            case TOP_TO_BOTTOM -> new Rect(innerX, innerY, innerW, Math.round(innerH * p));
            case BOTTOM_TO_TOP -> {
                int fh = Math.round(innerH * p);
                yield new Rect(innerX, innerY + innerH - fh, innerW, fh);
            }
        };

        if (fillRect.width() <= 0 || fillRect.height() <= 0) return;
        if (fillDrawable != null) {
            fillDrawable.draw(canvas, fillRect);
        } else {
            var fillTex = t.texture(xyz.eaker.etlib.ui.render.ThemeSlot.PROGRESS_FILL);
            if (fillTex != null) {
                int fillTint = fillColor != null ? fillColor : t.tint(xyz.eaker.etlib.ui.render.ThemeSlot.PROGRESS_FILL);
                canvas.drawTexture(
                        fillTex,
                        fillRect.x(), fillRect.y(), fillRect.width(), fillRect.height(),
                        xyz.eaker.etlib.ui.render.TextureSpec.multiplyArgb(fillTint, effectiveTint())
                );
            } else {
                canvas.fillRect(fillRect.x(), fillRect.y(), fillRect.width(), fillRect.height(), fc);
            }
        }
    }
}
