package xyz.eaker.etlib.ui.render;

import xyz.eaker.etlib.ui.core.Rect;

@FunctionalInterface
public interface IDrawable {

    void draw(IUICanvas canvas, Rect bounds);

    static IDrawable solid(int argb) {
        return (canvas, r) -> canvas.fillRect(r.x(), r.y(), r.width(), r.height(), argb);
    }

    static IDrawable standardPanel() {
        return (canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height());
    }

    static IDrawable standardPanel(int tintArgb) {
        return (canvas, r) -> canvas.drawStandardPanel(r.x(), r.y(), r.width(), r.height(), tintArgb);
    }

    static IDrawable slot() {
        return (canvas, r) -> canvas.drawSlotBackground(r.x(), r.y(), r.width(), r.height());
    }

    static IDrawable texture(TextureSpec spec) {
        return texture(spec, 0xFFFFFFFF);
    }

    static IDrawable texture(TextureSpec spec, int tintArgb) {
        return (canvas, r) -> canvas.drawTexture(spec, r.x(), r.y(), r.width(), r.height(), tintArgb);
    }

    static IDrawable themed(String slotKey) {
        return themed(slotKey, 0xFFFFFFFF);
    }

    static IDrawable themed(String slotKey, int extraTintArgb) {
        return (canvas, r) -> canvas.drawThemed(slotKey, r.x(), r.y(), r.width(), r.height(), extraTintArgb);
    }

    static IDrawable bordered(int bgColor, int borderColor) {
        return (canvas, r) -> {
            canvas.fillRect(r.x(), r.y(), r.width(), r.height(), bgColor);
            canvas.drawBorder(r.x(), r.y(), r.width(), r.height(), borderColor);
        };
    }
}
