package xyz.eaker.etlib.ui.render;

import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UICursor;

/**
 * Thin rendering abstraction isolating UI widgets from Minecraft 26.x GuiGraphics changes.
 * Supports texture + multiplicative tint rendering with automatic procedural 3D-bevel fallback.
 */
public interface IUICanvas {

    default UITheme theme() {
        return UITheme.global();
    }

    void fillRect(int x, int y, int width, int height, int argb);

    /**
     * Fills a vertical gradient rectangle (topArgb -> bottomArgb).
     * Headless canvases fall back to a flat {@link #fillRect}.
     */
    default void fillGradient(int x, int y, int width, int height, int topArgb, int bottomArgb) {
        fillRect(x, y, width, height, topArgb);
    }

    void drawBorder(int x, int y, int width, int height, int argb);

    /**
     * Draws a {@link TextureSpec} (UV, 9-slice, or native sprite) with multiplicative ARGB tinting.
     * Headless test canvases inherit a no-op default.
     */
    default void drawTexture(TextureSpec spec, int x, int y, int width, int height, int tintArgb) {}

    /**
     * Draws a sub-region of a UV {@link TextureSpec} (useful for animated progress arrows and flames).
     */
    default void drawTextureRegion(
            TextureSpec spec,
            int x, int y, int width, int height,
            int uOffset, int vOffset, int regionWidth, int regionHeight,
            int tintArgb
    ) {
        drawTexture(spec, x, y, width, height, tintArgb);
    }

    /**
     * Draws a radial pie-sweep portion of a {@link TextureSpec} (clockwise or counter-clockwise)
     * starting from {@code startAngleDeg} ({@code 0} = 12 o'clock / top-center) for normalized
     * {@code progress} in {@code [0, 1]}. Headless test canvases inherit a fallback to {@link #drawTexture}.
     */
    default void drawTextureRadial(
            TextureSpec spec,
            int x, int y, int width, int height,
            float progress, float startAngleDeg, boolean clockwise,
            int tintArgb
    ) {
        if (progress > 0f) {
            drawTexture(spec, x, y, width, height, tintArgb);
        }
    }

    /**
     * Attempts to draw a themed texture slot using the active {@link UITheme}'s texture and tint.
     *
     * @return {@code true} if a texture was configured and drawn; {@code false} if caller should fall back.
     */
    default boolean drawThemed(String slotKey, int x, int y, int width, int height) {
        return drawThemed(slotKey, x, y, width, height, 0xFFFFFFFF);
    }

    default boolean drawThemed(String slotKey, int x, int y, int width, int height, int extraTintArgb) {
        UITheme t = theme();
        TextureSpec spec = t.texture(slotKey);
        if (spec == null) {
            return false;
        }
        int finalTint = TextureSpec.multiplyArgb(t.tint(slotKey), extraTintArgb);
        drawTexture(spec, x, y, width, height, finalTint);
        return true;
    }

    /**
     * Draws a Minecraft-style 3D bevel panel (outer border, top-left highlight, bottom-right shadow, fill).
     */
    default void drawBevelPanel(int x, int y, int width, int height, int bgColor, int lightColor, int darkColor, int borderColor) {
        if (width <= 0 || height <= 0) return;
        fillRect(x, y, width, height, borderColor);
        if (width <= 2 || height <= 2) return;
        fillRect(x + 1, y + 1, width - 2, height - 2, bgColor);
        // top & left highlight
        fillRect(x + 1, y + 1, width - 3, 1, lightColor);
        fillRect(x + 1, y + 1, 1, height - 3, lightColor);
        // bottom & right shadow
        fillRect(x + 2, y + height - 2, width - 3, 1, darkColor);
        fillRect(x + width - 2, y + 2, 1, height - 3, darkColor);
    }

    default void drawStandardPanel(int x, int y, int width, int height) {
        drawStandardPanel(x, y, width, height, 0xFFFFFFFF);
    }

    default void drawStandardPanel(int x, int y, int width, int height, int extraTintArgb) {
        if (drawThemed(ThemeSlot.PANEL, x, y, width, height, extraTintArgb)) {
            return;
        }
        UITheme t = theme();
        drawBevelPanel(
                x, y, width, height,
                TextureSpec.multiplyArgb(t.panelBg(), extraTintArgb),
                TextureSpec.multiplyArgb(t.panelLight(), extraTintArgb),
                TextureSpec.multiplyArgb(t.panelDark(), extraTintArgb),
                t.panelBorder()
        );
    }

    int CORNER_TL_TOP = 1;
    int CORNER_TL_LEFT = 1 << 1;
    int CORNER_TR_TOP = 1 << 2;
    int CORNER_TR_RIGHT = 1 << 3;
    int CORNER_BL_BOTTOM = 1 << 4;
    int CORNER_BL_LEFT = 1 << 5;
    int CORNER_BR_BOTTOM = 1 << 6;
    int CORNER_BR_RIGHT = 1 << 7;

    /**
     * Draws {@link ThemeSlot#PANEL} while replacing any single-axis flush-fused outer corner
     * (indicated by {@code straightCornerMask}) with the corresponding straight-edge 9-slice
     * region so that protruding flush ears/tabs do not expose rounded 4x4 outer corner bevels.
     */
    default void drawStandardPanel(int x, int y, int width, int height, int extraTintArgb, int straightCornerMask) {
        drawStandardPanel(x, y, width, height, extraTintArgb);
        if (straightCornerMask == 0 || width <= 0 || height <= 0) {
            return;
        }
        UITheme t = theme();
        TextureSpec spec = t.texture(ThemeSlot.PANEL);
        if (spec == null || spec.mode() != TextureSpec.Mode.NINE_SLICE) {
            return;
        }
        int bl = Math.min(spec.borderLeft(), width);
        int br = Math.min(spec.borderRight(), Math.max(0, width - bl));
        int bt = Math.min(spec.borderTop(), height);
        int bb = Math.min(spec.borderBottom(), Math.max(0, height - bt));
        int centerW = spec.uWidth() - spec.borderLeft() - spec.borderRight();
        int centerH = spec.vHeight() - spec.borderTop() - spec.borderBottom();
        if (centerW <= 0 || centerH <= 0) {
            return;
        }
        int finalTint = TextureSpec.multiplyArgb(t.tint(ThemeSlot.PANEL), extraTintArgb);
        int uRight = spec.uWidth() - spec.borderRight();
        int vBottom = spec.vHeight() - spec.borderBottom();

        // Top-left corner
        boolean tlTop = (straightCornerMask & CORNER_TL_TOP) != 0;
        boolean tlLeft = (straightCornerMask & CORNER_TL_LEFT) != 0;
        if (tlTop && !tlLeft && bl > 0 && bt > 0) {
            drawTextureRegion(spec, x, y, bl, bt, spec.borderLeft(), 0, Math.min(bl, centerW), bt, finalTint);
        } else if (tlLeft && !tlTop && bl > 0 && bt > 0) {
            drawTextureRegion(spec, x, y, bl, bt, 0, spec.borderTop(), bl, Math.min(bt, centerH), finalTint);
        }

        // Top-right corner
        boolean trTop = (straightCornerMask & CORNER_TR_TOP) != 0;
        boolean trRight = (straightCornerMask & CORNER_TR_RIGHT) != 0;
        if (trTop && !trRight && br > 0 && bt > 0) {
            drawTextureRegion(spec, x + width - br, y, br, bt, spec.borderLeft(), 0, Math.min(br, centerW), bt, finalTint);
        } else if (trRight && !trTop && br > 0 && bt > 0) {
            drawTextureRegion(spec, x + width - br, y, br, bt, uRight, spec.borderTop(), br, Math.min(bt, centerH), finalTint);
        }

        // Bottom-left corner
        boolean blBottom = (straightCornerMask & CORNER_BL_BOTTOM) != 0;
        boolean blLeft = (straightCornerMask & CORNER_BL_LEFT) != 0;
        if (blBottom && !blLeft && bl > 0 && bb > 0) {
            drawTextureRegion(spec, x, y + height - bb, bl, bb, spec.borderLeft(), vBottom, Math.min(bl, centerW), bb, finalTint);
        } else if (blLeft && !blBottom && bl > 0 && bb > 0) {
            drawTextureRegion(spec, x, y + height - bb, bl, bb, 0, spec.borderTop(), bl, Math.min(bb, centerH), finalTint);
        }

        // Bottom-right corner
        boolean brBottom = (straightCornerMask & CORNER_BR_BOTTOM) != 0;
        boolean brRight = (straightCornerMask & CORNER_BR_RIGHT) != 0;
        if (brBottom && !brRight && br > 0 && bb > 0) {
            drawTextureRegion(spec, x + width - br, y + height - bb, br, bb, spec.borderLeft(), vBottom, Math.min(br, centerW), bb, finalTint);
        } else if (brRight && !brBottom && br > 0 && bb > 0) {
            drawTextureRegion(spec, x + width - br, y + height - bb, br, bb, uRight, spec.borderTop(), br, Math.min(bb, centerH), finalTint);
        }
    }

    default void drawSlotBackground(int x, int y, int width, int height) {
        drawSlotBackground(x, y, width, height, 0xFFFFFFFF);
    }

    default void drawSlotBackground(int x, int y, int width, int height, int extraTintArgb) {
        if (drawThemed(ThemeSlot.SLOT, x, y, width, height, extraTintArgb)) {
            return;
        }
        UITheme t = theme();
        // Recessed slot bevel: dark top-left, light bottom-right
        fillRect(x, y, width, height, t.slotBg());
        fillRect(x, y, width - 1, 1, t.slotDark());
        fillRect(x, y, 1, height - 1, t.slotDark());
        fillRect(x + 1, y + height - 1, width - 1, 1, t.slotLight());
        fillRect(x + width - 1, y + 1, 1, height - 1, t.slotLight());
    }

    /**
     * Draws an L-shaped inner corner junction patch (sized by {@link UITheme#innerCornerSize()})
     * where an ear/tab meets the main panel edge. No-op when {@code innerCornerSize <= 0}.
     */
    default void drawInnerCorner(String cornerSlotKey, int x, int y, int extraTintArgb) {
        UITheme t = theme();
        int size = t.innerCornerSize();
        if (size <= 0) {
            return;
        }
        if (drawThemed(cornerSlotKey, x, y, size, size, extraTintArgb)) {
            return;
        }
        int bg = TextureSpec.multiplyArgb(t.panelBg(), extraTintArgb);
        int light = TextureSpec.multiplyArgb(t.panelLight(), extraTintArgb);
        int dark = TextureSpec.multiplyArgb(t.panelDark(), extraTintArgb);
        int border = t.panelBorder();
        fillRect(x, y, size, size, bg);
        if (size < 2) {
            fillRect(x, y, 1, 1, border);
            return;
        }
        int bevel = Math.max(1, size - 2);
        switch (cornerSlotKey) {
            case ThemeSlot.INNER_CORNER_TL -> {
                fillRect(x, y, 1, 1, border);
                fillRect(x + 1, y, bevel, 1, light);
                fillRect(x, y + 1, bevel + 1, bevel, light);
            }
            case ThemeSlot.INNER_CORNER_TR -> {
                fillRect(x + size - 1, y, 1, 1, border);
                fillRect(x + 1, y, bevel, 1, dark);
                fillRect(x + size - 1, y + 1, 1, bevel, light);
            }
            case ThemeSlot.INNER_CORNER_BR -> {
                fillRect(x + size - 1, y + size - 1, 1, 1, border);
                fillRect(x + 1, y + 1, bevel + 1, bevel, dark);
                fillRect(x + 1, y + size - 1, bevel, 1, dark);
            }
            case ThemeSlot.INNER_CORNER_BL -> {
                fillRect(x, y + size - 1, 1, 1, border);
                fillRect(x, y + 1, 1, bevel, dark);
                fillRect(x + 1, y + size - 1, bevel, 1, light);
            }
            default -> {}
        }
    }

    void drawText(String text, int x, int y, int argb, boolean shadow);

    int measureTextWidth(String text);

    int fontHeight();

    /**
     * Draws a platform rich text object (e.g. MC {@code Component} or {@code FormattedCharSequence});
     * falls back to {@code toString()}.
     */
    default void drawRichText(Object component, int x, int y, int argb, boolean shadow) {
        if (component != null) {
            drawText(component.toString(), x, y, argb, shadow);
        }
    }

    default int measureRichTextWidth(Object component) {
        return component != null ? measureTextWidth(component.toString()) : 0;
    }

    /**
     * Wraps a platform rich text object or plain string into lines fitting within {@code maxWidth}.
     */
    default java.util.List<?> splitRichText(Object component, int maxWidth) {
        if (component == null) return java.util.List.of();
        String text = component.toString();
        if (text.isEmpty() || maxWidth <= 0) return java.util.List.of(text);
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                lines.add(current.toString());
                current.setLength(0);
                continue;
            }
            String next = current.toString() + ch;
            if (!current.isEmpty() && measureTextWidth(next) > maxWidth) {
                lines.add(current.toString());
                current.setLength(0);
            }
            current.append(ch);
        }
        if (!current.isEmpty() || lines.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * Draws a platform item stack (e.g. MC {@code ItemStack}) with optional custom count text overlay.
     */
    default void drawItem(Object itemStack, int x, int y, String countOverlay) {}

    /**
     * Draws a platform fluid stack (e.g. NeoForge {@code FluidStack}) tiled inside the given rectangle.
     * Returns {@code true} if handled natively; {@code false} allows widgets to draw a fallback fill.
     */
    default boolean drawFluid(Object fluidStack, int x, int y, int width, int height) {
        return false;
    }

    /**
     * Draws a platform-native tooltip (e.g. MC {@code List<Component>} + optional {@code TooltipComponent}
     * or {@code ItemStack} tooltip). Returns {@code true} if handled natively; {@code false} falls back
     * to {@code UIRoot}'s built-in string tooltip box.
     */
    default boolean drawNativeTooltip(java.util.List<?> lines, Object tooltipImage, Object itemContext, int mouseX, int mouseY) {
        return false;
    }

    void pushScissor(Rect rect);

    void popScissor();

    void pushTranslate(int dx, int dy);

    void popTranslate();

    /**
     * Pushes a 2D scale transform anchored at {@code (pivotX, pivotY)} (e.g. for compact item counts).
     */
    default void pushScale(float scaleX, float scaleY, int pivotX, int pivotY) {}

    default void popScale() {}

    /**
     * Requests a platform mouse cursor shape for the current frame (no-op on headless test canvases).
     */
    default void requestCursor(UICursor cursor) {}
}
