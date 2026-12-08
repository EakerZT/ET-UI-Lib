package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.core.Constraints;
import xyz.eaker.etlib.ui.core.Size;
import xyz.eaker.etlib.ui.core.State;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.TextureSpec;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Texture-based crafting / processing progress widget bound to a normalized [0.0, 1.0] ratio.
 *
 * <p>Supports a background (empty) {@link TextureSpec}, a foreground (full) {@link TextureSpec},
 * and 6 progress reveal modes: 4 linear UV-cropped directions plus clockwise and counter-clockwise
 * radial pie-sweep modes.
 *
 * <p>For simple solid-color bars without custom textures, use {@link SolidProgressBar}.
 */
public class ProgressBar extends UIElement {

    public enum Direction {
        LEFT_TO_RIGHT,
        RIGHT_TO_LEFT,
        BOTTOM_TO_TOP,
        TOP_TO_BOTTOM,
        /** Clockwise radial pie-sweep starting from {@link #startAngle(float)} (default 12 o'clock). */
        RADIAL_CW,
        /** Counter-clockwise radial pie-sweep starting from {@link #startAngle(float)} (default 12 o'clock). */
        RADIAL_CCW
    }

    private final Supplier<Float> progressSupplier;
    private TextureSpec backgroundTexture;
    private TextureSpec foregroundTexture;
    private Direction direction = Direction.LEFT_TO_RIGHT;
    private float startAngleDeg = 0f;
    private int backgroundTint = 0xFFFFFFFF;
    private int foregroundTint = 0xFFFFFFFF;

    public ProgressBar(State<Float> progressState) {
        this(Objects.requireNonNull(progressState)::get);
    }

    public ProgressBar(Supplier<Float> progressSupplier) {
        this.progressSupplier = Objects.requireNonNull(progressSupplier);
    }

    public ProgressBar backgroundTexture(TextureSpec backgroundTexture) {
        this.backgroundTexture = backgroundTexture;
        markLayoutDirty();
        return this;
    }

    public ProgressBar foregroundTexture(TextureSpec foregroundTexture) {
        this.foregroundTexture = foregroundTexture;
        markLayoutDirty();
        return this;
    }

    public ProgressBar textures(TextureSpec backgroundTexture, TextureSpec foregroundTexture) {
        this.backgroundTexture = backgroundTexture;
        this.foregroundTexture = foregroundTexture;
        markLayoutDirty();
        return this;
    }

    public ProgressBar direction(Direction direction) {
        this.direction = Objects.requireNonNull(direction);
        return this;
    }

    /**
     * Start angle in degrees for {@link Direction#RADIAL_CW} / {@link Direction#RADIAL_CCW}.
     * {@code 0} = 12 o'clock (top), {@code 90} = 3 o'clock (right), {@code 180} = 6 o'clock, {@code 270} = 9 o'clock.
     */
    public ProgressBar startAngle(float degrees) {
        this.startAngleDeg = degrees;
        return this;
    }

    public ProgressBar backgroundTint(int argb) {
        this.backgroundTint = argb;
        return this;
    }

    public ProgressBar foregroundTint(int argb) {
        this.foregroundTint = argb;
        return this;
    }

    public Direction direction() {
        return direction;
    }

    public float startAngle() {
        return startAngleDeg;
    }

    public TextureSpec backgroundTexture() {
        return backgroundTexture;
    }

    public TextureSpec foregroundTexture() {
        return foregroundTexture;
    }

    public float currentProgress() {
        Float v = progressSupplier.get();
        if (v == null || v.isNaN()) return 0f;
        return Math.max(0f, Math.min(1f, v));
    }

    @Override
    protected Size onMeasure(Constraints constraints) {
        TextureSpec ref = backgroundTexture != null ? backgroundTexture : foregroundTexture;
        int defaultW = (ref != null && ref.uWidth() > 0) ? ref.uWidth() : 22;
        int defaultH = (ref != null && ref.vHeight() > 0) ? ref.vHeight() : 16;
        int w = constraints.hasBoundedWidth() ? Math.min(defaultW, constraints.maxW()) : defaultW;
        int h = constraints.hasBoundedHeight() ? Math.min(defaultH, constraints.maxH()) : defaultH;
        return new Size(w, h);
    }

    @Override
    protected void onRender(IUICanvas canvas) {
        int x = globalRect.x();
        int y = globalRect.y();
        int w = globalRect.width();
        int h = globalRect.height();
        if (w <= 0 || h <= 0) return;

        int nodeTint = effectiveTint();
        if (backgroundTexture != null) {
            canvas.drawTexture(backgroundTexture, x, y, w, h, TextureSpec.multiplyArgb(backgroundTint, nodeTint));
        }

        float p = currentProgress();
        if (p <= 0f || foregroundTexture == null) return;

        int fgTint = TextureSpec.multiplyArgb(foregroundTint, nodeTint);
        if (p >= 1f) {
            canvas.drawTexture(foregroundTexture, x, y, w, h, fgTint);
            return;
        }

        int srcW = foregroundTexture.uWidth();
        int srcH = foregroundTexture.vHeight();
        switch (direction) {
            case LEFT_TO_RIGHT -> {
                int dstW = Math.round(w * p);
                int regW = Math.round(srcW * p);
                if (dstW > 0 && regW > 0) {
                    canvas.drawTextureRegion(foregroundTexture, x, y, dstW, h, 0, 0, regW, srcH, fgTint);
                }
            }
            case RIGHT_TO_LEFT -> {
                int dstW = Math.round(w * p);
                int regW = Math.round(srcW * p);
                if (dstW > 0 && regW > 0) {
                    canvas.drawTextureRegion(
                            foregroundTexture,
                            x + (w - dstW), y, dstW, h,
                            srcW - regW, 0, regW, srcH,
                            fgTint
                    );
                }
            }
            case TOP_TO_BOTTOM -> {
                int dstH = Math.round(h * p);
                int regH = Math.round(srcH * p);
                if (dstH > 0 && regH > 0) {
                    canvas.drawTextureRegion(foregroundTexture, x, y, w, dstH, 0, 0, srcW, regH, fgTint);
                }
            }
            case BOTTOM_TO_TOP -> {
                int dstH = Math.round(h * p);
                int regH = Math.round(srcH * p);
                if (dstH > 0 && regH > 0) {
                    canvas.drawTextureRegion(
                            foregroundTexture,
                            x, y + (h - dstH), w, dstH,
                            0, srcH - regH, srcW, regH,
                            fgTint
                    );
                }
            }
            case RADIAL_CW -> canvas.drawTextureRadial(
                    foregroundTexture, x, y, w, h, p, startAngleDeg, true, fgTint
            );
            case RADIAL_CCW -> canvas.drawTextureRadial(
                    foregroundTexture, x, y, w, h, p, startAngleDeg, false, fgTint
            );
        }
    }
}
