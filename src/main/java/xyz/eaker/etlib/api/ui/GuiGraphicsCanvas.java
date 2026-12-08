package xyz.eaker.etlib.api.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Matrix3x2f;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UICursor;
import xyz.eaker.etlib.ui.render.TextureSpec;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.UITheme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Thin MC 26.1 GuiGraphicsExtractor adapter implementing IUICanvas with native texture,
 * 9-slice, sprite, and multiplicative ARGB tint support.
 */
public class GuiGraphicsCanvas implements IUICanvas {

    private final GuiGraphicsExtractor graphics;
    private final Font font;
    private final UITheme theme;
    private final Deque<int[]> translateStack = new ArrayDeque<>();
    private int offsetX = 0;
    private int offsetY = 0;

    public GuiGraphicsCanvas(GuiGraphicsExtractor graphics, Font font) {
        this(graphics, font, UITheme.global());
    }

    public GuiGraphicsCanvas(GuiGraphicsExtractor graphics, Font font, UITheme theme) {
        this.graphics = graphics;
        this.font = font;
        this.theme = theme != null ? theme : UITheme.global();
    }

    @Override
    public UITheme theme() {
        return theme;
    }

    public GuiGraphicsExtractor raw() {
        return graphics;
    }

    @Override
    public void fillRect(int x, int y, int width, int height, int argb) {
        if (width <= 0 || height <= 0) return;
        int rx = x + offsetX;
        int ry = y + offsetY;
        graphics.fill(rx, ry, rx + width, ry + height, argb);
    }

    @Override
    public void fillGradient(int x, int y, int width, int height, int topArgb, int bottomArgb) {
        if (width <= 0 || height <= 0) return;
        int rx = x + offsetX;
        int ry = y + offsetY;
        graphics.fillGradient(rx, ry, rx + width, ry + height, topArgb, bottomArgb);
    }

    @Override
    public void drawBorder(int x, int y, int width, int height, int argb) {
        if (width <= 0 || height <= 0) return;
        fillRect(x, y, width, 1, argb);
        fillRect(x, y + height - 1, width, 1, argb);
        fillRect(x, y, 1, height, argb);
        fillRect(x + width - 1, y, 1, height, argb);
    }

    @Override
    public void drawTexture(TextureSpec spec, int x, int y, int width, int height, int tintArgb) {
        if (spec == null || width <= 0 || height <= 0) return;
        Identifier id = Identifier.parse(spec.resourceId());
        int rx = x + offsetX;
        int ry = y + offsetY;

        switch (spec.mode()) {
            case SPRITE -> graphics.blitSprite(RenderPipelines.GUI_TEXTURED, id, rx, ry, width, height, tintArgb);
            case UV -> graphics.blit(
                    RenderPipelines.GUI_TEXTURED, id,
                    rx, ry,
                    (float) spec.u(), (float) spec.v(),
                    width, height,
                    spec.uWidth(), spec.vHeight(),
                    spec.textureWidth(), spec.textureHeight(),
                    tintArgb
            );
            case NINE_SLICE -> drawNineSlice(id, spec, rx, ry, width, height, tintArgb);
        }
    }

    @Override
    public void drawTextureRegion(
            TextureSpec spec,
            int x, int y, int width, int height,
            int uOffset, int vOffset, int regionWidth, int regionHeight,
            int tintArgb
    ) {
        if (spec == null || width <= 0 || height <= 0 || regionWidth <= 0 || regionHeight <= 0) return;
        Identifier id = Identifier.parse(spec.resourceId());
        int rx = x + offsetX;
        int ry = y + offsetY;
        graphics.blit(
                RenderPipelines.GUI_TEXTURED, id,
                rx, ry,
                (float) (spec.u() + uOffset), (float) (spec.v() + vOffset),
                width, height,
                regionWidth, regionHeight,
                spec.textureWidth(), spec.textureHeight(),
                tintArgb
        );
    }

    @Override
    public void drawTextureRadial(
            TextureSpec spec,
            int x, int y, int width, int height,
            float progress, float startAngleDeg, boolean clockwise,
            int tintArgb
    ) {
        if (spec == null || width <= 0 || height <= 0 || progress <= 0f) return;
        float clamped = Math.min(1f, progress);
        if (clamped >= 1f) {
            drawTexture(spec, x, y, width, height, tintArgb);
            return;
        }
        Identifier id = Identifier.parse(spec.resourceId());
        int rx = x + offsetX;
        int ry = y + offsetY;
        float tw = Math.max(1, spec.textureWidth());
        float th = Math.max(1, spec.textureHeight());
        float u0 = spec.u() / tw;
        float v0 = spec.v() / th;
        float u1 = (spec.u() + spec.uWidth()) / tw;
        float v1 = (spec.v() + spec.vHeight()) / th;

        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(id);
        TextureSetup textureSetup = TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle scissor = graphics.peekScissorStack();
        ScreenRectangle bounds = new ScreenRectangle(rx, ry, width, height).transformMaxBounds(pose);
        if (scissor != null) {
            bounds = bounds.intersection(scissor);
        }
        if (bounds == null) return;

        graphics.submitGuiElementRenderState(new RadialTextureRenderState(
                RenderPipelines.GUI_TEXTURED,
                textureSetup,
                pose,
                rx, ry, width, height,
                u0, v0, u1, v1,
                clamped, startAngleDeg, clockwise,
                tintArgb,
                scissor,
                bounds
        ));
    }

    private record RadialTextureRenderState(
            RenderPipeline pipeline,
            TextureSetup textureSetup,
            Matrix3x2f pose,
            int x, int y, int width, int height,
            float u0, float v0, float u1, float v1,
            float progress, float startAngleDeg, boolean clockwise,
            int color,
            ScreenRectangle scissorArea,
            ScreenRectangle bounds
    ) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer consumer) {
            float sweep = progress * 360f;
            float startNorm = ((startAngleDeg % 360f) + 360f) % 360f;

            // Collect ordered sweep offsets [0, ..., sweep] stopping at every 45/135/225/315-deg rectangle corner.
            float[] offsets = new float[6];
            int count = 0;
            offsets[count++] = 0f;

            float cursor = 0f;
            while (cursor < sweep && count < 5) {
                float nextCornerOffset = nextCornerOffset(startNorm, cursor, clockwise);
                if (nextCornerOffset >= sweep - 1e-4f) {
                    break;
                }
                offsets[count++] = nextCornerOffset;
                cursor = nextCornerOffset;
            }
            offsets[count++] = sweep;

            float cx = x + width * 0.5f;
            float cy = y + height * 0.5f;
            float cu = (u0 + u1) * 0.5f;
            float cv = (v0 + v1) * 0.5f;

            for (int i = 0; i < count - 1; i++) {
                float degA = startNorm + (clockwise ? offsets[i] : -offsets[i]);
                float degB = startNorm + (clockwise ? offsets[i + 1] : -offsets[i + 1]);
                float[] pA = borderPoint(degA);
                float[] pB = borderPoint(degB);

                // Match BlitRenderState's screen-space winding order (< 0 cross product)
                float[] v1p = clockwise ? pB : pA;
                float[] v2p = clockwise ? pA : pB;

                emitVertex(consumer, cx, cy, cu, cv);
                emitVertex(consumer, x + v1p[0] * width, y + v1p[1] * height, lerp(u0, u1, v1p[0]), lerp(v0, v1, v1p[1]));
                emitVertex(consumer, x + v2p[0] * width, y + v2p[1] * height, lerp(u0, u1, v2p[0]), lerp(v0, v1, v2p[1]));
                emitVertex(consumer, x + v2p[0] * width, y + v2p[1] * height, lerp(u0, u1, v2p[0]), lerp(v0, v1, v2p[1]));
            }
        }

        private void emitVertex(VertexConsumer consumer, float px, float py, float u, float v) {
            consumer.addVertexWith2DPose(pose, px, py).setUv(u, v).setColor(color);
        }

        private static float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }

        private static float nextCornerOffset(float startNorm, float currentOffset, boolean clockwise) {
            float curAngle = startNorm + (clockwise ? currentOffset : -currentOffset);
            float best = Float.MAX_VALUE;
            for (int k = 0; k < 4; k++) {
                float corner = 45f + k * 90f;
                float delta = clockwise
                        ? ((corner - curAngle) % 360f + 360f) % 360f
                        : ((curAngle - corner) % 360f + 360f) % 360f;
                if (delta <= 1e-4f) {
                    delta = 360f;
                }
                if (delta < best) {
                    best = delta;
                }
            }
            return currentOffset + best;
        }

        private static float[] borderPoint(float deg) {
            double rad = Math.toRadians(deg);
            float dx = (float) Math.sin(rad);
            float dy = (float) -Math.cos(rad);
            float scale = 0.5f / Math.max(Math.abs(dx), Math.abs(dy));
            return new float[]{0.5f + dx * scale, 0.5f + dy * scale};
        }
    }

    private void drawNineSlice(Identifier id, TextureSpec spec, int x, int y, int w, int h, int tint) {
        int bl = Math.min(spec.borderLeft(), w);
        int br = Math.min(spec.borderRight(), Math.max(0, w - bl));
        int bt = Math.min(spec.borderTop(), h);
        int bb = Math.min(spec.borderBottom(), Math.max(0, h - bt));

        int centerDstW = Math.max(0, w - bl - br);
        int centerDstH = Math.max(0, h - bt - bb);

        int u0 = spec.u();
        int v0 = spec.v();
        int uCenter = u0 + spec.borderLeft();
        int vCenter = v0 + spec.borderTop();
        int uRight = u0 + spec.uWidth() - spec.borderRight();
        int vBottom = v0 + spec.vHeight() - spec.borderBottom();
        int centerSrcW = Math.max(0, spec.uWidth() - spec.borderLeft() - spec.borderRight());
        int centerSrcH = Math.max(0, spec.vHeight() - spec.borderTop() - spec.borderBottom());

        int tw = spec.textureWidth();
        int th = spec.textureHeight();

        // Top row
        if (bt > 0) {
            blitSlice(id, x, y, bl, bt, u0, v0, bl, bt, tw, th, tint);
            blitSlice(id, x + bl, y, centerDstW, bt, uCenter, v0, centerSrcW, bt, tw, th, tint);
            blitSlice(id, x + bl + centerDstW, y, br, bt, uRight, v0, br, bt, tw, th, tint);
        }
        // Middle row
        if (centerDstH > 0) {
            blitSlice(id, x, y + bt, bl, centerDstH, u0, vCenter, bl, centerSrcH, tw, th, tint);
            blitSlice(id, x + bl, y + bt, centerDstW, centerDstH, uCenter, vCenter, centerSrcW, centerSrcH, tw, th, tint);
            blitSlice(id, x + bl + centerDstW, y + bt, br, centerDstH, uRight, vCenter, br, centerSrcH, tw, th, tint);
        }
        // Bottom row
        if (bb > 0) {
            blitSlice(id, x, y + bt + centerDstH, bl, bb, u0, vBottom, bl, bb, tw, th, tint);
            blitSlice(id, x + bl, y + bt + centerDstH, centerDstW, bb, uCenter, vBottom, centerSrcW, bb, tw, th, tint);
            blitSlice(id, x + bl + centerDstW, y + bt + centerDstH, br, bb, uRight, vBottom, br, bb, tw, th, tint);
        }
    }

    private void blitSlice(
            Identifier id,
            int dx, int dy, int dw, int dh,
            int su, int sv, int sw, int sh,
            int tw, int th, int tint
    ) {
        if (dw <= 0 || dh <= 0 || sw <= 0 || sh <= 0) return;
        graphics.blit(
                RenderPipelines.GUI_TEXTURED, id,
                dx, dy,
                (float) su, (float) sv,
                dw, dh,
                sw, sh,
                tw, th,
                tint
        );
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        graphics.text(font, text, x + offsetX, y + offsetY, argb, shadow);
    }

    @Override
    public int measureTextWidth(String text) {
        return font.width(text);
    }

    @Override
    public int fontHeight() {
        return font.lineHeight;
    }

    @Override
    public void drawRichText(Object component, int x, int y, int argb, boolean shadow) {
        if (component instanceof FormattedCharSequence seq) {
            graphics.text(font, seq, x + offsetX, y + offsetY, argb, shadow);
        } else if (component instanceof Component comp) {
            graphics.text(font, comp, x + offsetX, y + offsetY, argb, shadow);
        } else if (component != null) {
            drawText(component.toString(), x, y, argb, shadow);
        }
    }

    @Override
    public int measureRichTextWidth(Object component) {
        if (component instanceof FormattedCharSequence seq) {
            return font.width(seq);
        }
        if (component instanceof FormattedText ft) {
            return font.width(ft);
        }
        return component != null ? font.width(component.toString()) : 0;
    }

    @Override
    public List<?> splitRichText(Object component, int maxWidth) {
        if (component == null) return List.of();
        if (maxWidth <= 0) return List.of(component);
        if (component instanceof FormattedText ft) {
            return font.split(ft, maxWidth);
        }
        return font.split(Component.literal(component.toString()), maxWidth);
    }

    public static int measureWidth(Font font, Object text) {
        if (text == null) return 0;
        if (text instanceof FormattedCharSequence seq) return font.width(seq);
        if (text instanceof FormattedText ft) return font.width(ft);
        return font.width(text.toString());
    }

    public static List<?> splitText(Font font, Object text, int maxWidth) {
        if (text == null) return List.of();
        if (maxWidth <= 0) return List.of(text);
        if (text instanceof FormattedText ft) return font.split(ft, maxWidth);
        return font.split(Component.literal(text.toString()), maxWidth);
    }

    @Override
    public void drawItem(Object itemStack, int x, int y, String countOverlay) {
        if (!(itemStack instanceof ItemStack stack) || stack.isEmpty()) return;
        int rx = x + offsetX;
        int ry = y + offsetY;
        graphics.fakeItem(stack, rx, ry);
        graphics.itemDecorations(font, stack, rx, ry, countOverlay);
    }

    @Override
    public boolean drawFluid(Object fluidStack, int x, int y, int width, int height) {
        if (!(fluidStack instanceof FluidStack stack) || stack.isEmpty() || width <= 0 || height <= 0) {
            return false;
        }
        FluidModel model = Minecraft.getInstance()
                .getModelManager()
                .getFluidStateModelSet()
                .get(stack.getFluid().defaultFluidState());
        if (model == null || model.stillMaterial() == null) {
            return false;
        }
        TextureAtlasSprite sprite = model.stillMaterial().sprite();
        int tint = model.fluidTintSource() != null
                ? model.fluidTintSource().colorAsStack(stack)
                : 0xFFFFFFFF;
        if ((tint & 0xFF000000) == 0) {
            tint |= 0xFF000000;
        }

        int rx = x + offsetX;
        int ry = y + offsetY;
        graphics.enableScissor(rx, ry, rx + width, ry + height);
        try {
            int tile = 16;
            for (int ty = ry; ty < ry + height; ty += tile) {
                for (int tx = rx; tx < rx + width; tx += tile) {
                    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, tx, ty, tile, tile, tint);
                }
            }
        } finally {
            graphics.disableScissor();
        }
        return true;
    }

    @Override
    public boolean drawNativeTooltip(List<?> lines, Object tooltipImage, Object itemContext, int mouseX, int mouseY) {
        if (itemContext instanceof ItemStack stack && !stack.isEmpty() && (lines == null || lines.isEmpty())) {
            graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
            return true;
        }
        if (lines == null || lines.isEmpty()) return false;

        List<Component> components = new ArrayList<>(lines.size());
        for (Object line : lines) {
            if (line instanceof Component c) {
                components.add(c);
            } else if (line != null) {
                components.add(Component.literal(line.toString()));
            }
        }
        if (components.isEmpty()) return false;

        Optional<TooltipComponent> image = tooltipImage instanceof TooltipComponent tc
                ? Optional.of(tc)
                : Optional.empty();
        if (itemContext instanceof ItemStack stack && !stack.isEmpty()) {
            graphics.setTooltipForNextFrame(font, components, image, stack, mouseX, mouseY);
        } else {
            graphics.setTooltipForNextFrame(font, components, image, mouseX, mouseY);
        }
        return true;
    }

    @Override
    public void pushScissor(Rect rect) {
        int rx = rect.x() + offsetX;
        int ry = rect.y() + offsetY;
        graphics.enableScissor(rx, ry, rx + rect.width(), ry + rect.height());
    }

    @Override
    public void popScissor() {
        graphics.disableScissor();
    }

    @Override
    public void pushTranslate(int dx, int dy) {
        translateStack.push(new int[]{dx, dy});
        offsetX += dx;
        offsetY += dy;
    }

    @Override
    public void popTranslate() {
        if (!translateStack.isEmpty()) {
            int[] top = translateStack.pop();
            offsetX -= top[0];
            offsetY -= top[1];
        }
    }

    @Override
    public void pushScale(float scaleX, float scaleY, int pivotX, int pivotY) {
        int px = pivotX + offsetX;
        int py = pivotY + offsetY;
        graphics.pose().pushMatrix();
        graphics.pose().translate(px, py);
        graphics.pose().scale(scaleX, scaleY);
        graphics.pose().translate(-px, -py);
    }

    @Override
    public void popScale() {
        graphics.pose().popMatrix();
    }

    @Override
    public void requestCursor(UICursor cursor) {
        if (cursor == null || cursor == UICursor.DEFAULT) return;
        CursorType mcCursor = switch (cursor) {
            case POINTER -> CursorTypes.POINTING_HAND;
            case IBEAM -> CursorTypes.IBEAM;
            case CROSSHAIR -> CursorTypes.CROSSHAIR;
            case RESIZE_NS -> CursorTypes.RESIZE_NS;
            case RESIZE_EW -> CursorTypes.RESIZE_EW;
            case RESIZE_ALL -> CursorTypes.RESIZE_ALL;
            case NOT_ALLOWED -> CursorTypes.NOT_ALLOWED;
            default -> CursorTypes.ARROW;
        };
        graphics.requestCursor(mcCursor);
    }
}
