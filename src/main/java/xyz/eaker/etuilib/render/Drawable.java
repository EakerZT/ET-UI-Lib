package xyz.eaker.etuilib.render;

import xyz.eaker.etuilib.core.Rect;

@FunctionalInterface
public interface Drawable {

    void draw(UICanvas canvas, Rect bounds);

    static Drawable solid(int argb) {
        return (canvas, r) -> canvas.fillRect(r.x(), r.y(), r.width(), r.height(), argb);
    }

    static Drawable standardPanel() {
        return (canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height());
    }

    static Drawable standardPanel(int tintArgb) {
        return (canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), tintArgb);
    }

    static Drawable slot() {
        return (canvas, r) -> canvas.drawSlotBackground(r.x(), r.y(), r.width(), r.height());
    }

    static Drawable texture(TextureSpec spec) {
        return texture(spec, 0xFFFFFFFF);
    }

    static Drawable texture(TextureSpec spec, int tintArgb) {
        return (canvas, r) -> canvas.drawTexture(spec, r.x(), r.y(), r.width(), r.height(), tintArgb);
    }

    static Drawable themed(String slotKey) {
        return themed(slotKey, 0xFFFFFFFF);
    }

    static Drawable themed(String slotKey, int extraTintArgb) {
        return (canvas, r) -> canvas.drawThemed(slotKey, r.x(), r.y(), r.width(), r.height(), extraTintArgb);
    }

    static Drawable bordered(int bgColor, int borderColor) {
        return (canvas, r) -> {
            canvas.fillRect(r.x(), r.y(), r.width(), r.height(), bgColor);
            canvas.drawBorder(r.x(), r.y(), r.width(), r.height(), borderColor);
        };
    }
}
