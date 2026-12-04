package xyz.eaker.etuilib.core;

public record Size(int width, int height) {
    public static final Size ZERO = new Size(0, 0);
}
