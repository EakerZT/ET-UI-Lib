package xyz.eaker.etlib.ui.render;

import java.util.Objects;

/**
 * Platform-independent texture specification supporting UV regions, 9-slice borders,
 * and Minecraft native GUI sprites. Always rendered with multiplicative ARGB tinting.
 */
public record TextureSpec(
        Mode mode,
        String resourceId,
        int textureWidth,
        int textureHeight,
        int u,
        int v,
        int uWidth,
        int vHeight,
        int borderLeft,
        int borderTop,
        int borderRight,
        int borderBottom,
        boolean tiled
) {

    public enum Mode {
        /** Direct UV region (or full texture) stretch draw. */
        UV,
        /** 9-slice border-preserving draw (supports open edges when any border == 0). */
        NINE_SLICE,
        /** Native Minecraft GUI atlas sprite (blitSprite, respects .png.mcmeta scaling). */
        SPRITE
    }

    /** Edge omitted when deriving a seamless tab or ear from a 4-sided 9-slice panel texture. */
    public enum OpenSide {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    public TextureSpec {
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(resourceId, "resourceId must not be null");
    }

    public static TextureSpec full(String resourceId, int width, int height) {
        return new TextureSpec(Mode.UV, resourceId, width, height, 0, 0, width, height, 0, 0, 0, 0, false);
    }

    public static TextureSpec uv(String resourceId, int texW, int texH, int u, int v, int uW, int vH) {
        return new TextureSpec(Mode.UV, resourceId, texW, texH, u, v, uW, vH, 0, 0, 0, 0, false);
    }

    public static TextureSpec nineSlice(String resourceId, int width, int height, int border) {
        return nineSlice(resourceId, width, height, 0, 0, width, height, border, border, border, border, false);
    }

    public static TextureSpec nineSlice(
            String resourceId, int width, int height,
            int borderLeft, int borderTop, int borderRight, int borderBottom
    ) {
        return nineSlice(resourceId, width, height, 0, 0, width, height, borderLeft, borderTop, borderRight, borderBottom, false);
    }

    public static TextureSpec nineSlice(
            String resourceId, int texW, int texH,
            int u, int v, int uW, int vH,
            int borderLeft, int borderTop, int borderRight, int borderBottom,
            boolean tiled
    ) {
        return new TextureSpec(
                Mode.NINE_SLICE, resourceId, texW, texH, u, v, uW, vH,
                Math.max(0, borderLeft), Math.max(0, borderTop),
                Math.max(0, borderRight), Math.max(0, borderBottom),
                tiled
        );
    }

    public static TextureSpec sprite(String spriteId) {
        return new TextureSpec(Mode.SPRITE, spriteId, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false);
    }

    /**
     * Derives an open-edged 9-slice from this texture by cropping away the border on {@code side}
     * and zeroing that side's border thickness. Non-9-slice specs are returned unchanged.
     */
    public TextureSpec withOpenSide(OpenSide side) {
        if (side == null || mode != Mode.NINE_SLICE) {
            return this;
        }
        return switch (side) {
            case TOP -> borderTop == 0 ? this : new TextureSpec(
                    mode, resourceId, textureWidth, textureHeight,
                    u, v + borderTop, uWidth, Math.max(1, vHeight - borderTop),
                    borderLeft, 0, borderRight, borderBottom, tiled
            );
            case BOTTOM -> borderBottom == 0 ? this : new TextureSpec(
                    mode, resourceId, textureWidth, textureHeight,
                    u, v, uWidth, Math.max(1, vHeight - borderBottom),
                    borderLeft, borderTop, borderRight, 0, tiled
            );
            case LEFT -> borderLeft == 0 ? this : new TextureSpec(
                    mode, resourceId, textureWidth, textureHeight,
                    u + borderLeft, v, Math.max(1, uWidth - borderLeft), vHeight,
                    0, borderTop, borderRight, borderBottom, tiled
            );
            case RIGHT -> borderRight == 0 ? this : new TextureSpec(
                    mode, resourceId, textureWidth, textureHeight,
                    u, v, Math.max(1, uWidth - borderRight), vHeight,
                    borderLeft, borderTop, 0, borderBottom, tiled
            );
        };
    }

    /**
     * Multiplies two ARGB colors channel-by-channel (0xFFFFFFFF is identity).
     */
    public static int multiplyArgb(int a, int b) {
        if (a == 0xFFFFFFFF) return b;
        if (b == 0xFFFFFFFF) return a;
        int alpha = ((a >>> 24) * (b >>> 24)) / 255;
        int red   = (((a >>> 16) & 0xFF) * ((b >>> 16) & 0xFF)) / 255;
        int green = (((a >>> 8) & 0xFF) * ((b >>> 8) & 0xFF)) / 255;
        int blue  = ((a & 0xFF) * (b & 0xFF)) / 255;
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }
}
