package xyz.eaker.etlib.ui.core;

/**
 * Single-pass layout constraints passed top-down during measure().
 */
public record Constraints(int minW, int maxW, int minH, int maxH) {

    public static final int UNBOUNDED = Integer.MAX_VALUE / 4;

    public Constraints {
        minW = Math.max(0, minW);
        minH = Math.max(0, minH);
        maxW = Math.max(minW, maxW);
        maxH = Math.max(minH, maxH);
    }

    public static Constraints loose(int maxW, int maxH) {
        return new Constraints(0, maxW, 0, maxH);
    }

    public static Constraints tight(int width, int height) {
        return new Constraints(width, width, height, height);
    }

    public static Constraints unbounded() {
        return new Constraints(0, UNBOUNDED, 0, UNBOUNDED);
    }

    public boolean hasBoundedWidth() {
        return maxW < UNBOUNDED;
    }

    public boolean hasBoundedHeight() {
        return maxH < UNBOUNDED;
    }

    public int clampWidth(int w) {
        return Math.max(minW, Math.min(maxW, w));
    }

    public int clampHeight(int h) {
        return Math.max(minH, Math.min(maxH, h));
    }

    public Size clamp(int w, int h) {
        return new Size(clampWidth(w), clampHeight(h));
    }

    public Constraints deflate(Insets insets) {
        int h = insets.horizontal();
        int v = insets.vertical();
        return new Constraints(
                Math.max(0, minW - h),
                hasBoundedWidth() ? Math.max(0, maxW - h) : UNBOUNDED,
                Math.max(0, minH - v),
                hasBoundedHeight() ? Math.max(0, maxH - v) : UNBOUNDED
        );
    }
}
