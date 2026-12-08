package xyz.eaker.etlib.ui.core;

public record Rect(int x, int y, int width, int height) {

    public static final Rect ZERO = new Rect(0, 0, 0, 0);

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public boolean isEmpty() {
        return width <= 0 || height <= 0;
    }

    public boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    public boolean intersects(Rect other) {
        if (other == null || isEmpty() || other.isEmpty()) return false;
        return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
    }

    public Rect translate(int dx, int dy) {
        return new Rect(x + dx, y + dy, width, height);
    }

    public Rect intersect(Rect other) {
        int nx = Math.max(x, other.x);
        int ny = Math.max(y, other.y);
        int nr = Math.min(right(), other.right());
        int nb = Math.min(bottom(), other.bottom());
        if (nr <= nx || nb <= ny) {
            return ZERO;
        }
        return new Rect(nx, ny, nr - nx, nb - ny);
    }
}
