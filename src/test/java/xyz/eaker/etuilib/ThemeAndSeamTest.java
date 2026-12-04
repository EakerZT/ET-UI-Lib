package xyz.eaker.etuilib;

import org.junit.jupiter.api.Test;
import xyz.eaker.etuilib.core.Rect;
import xyz.eaker.etuilib.core.State;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.core.UIRoot;
import xyz.eaker.etuilib.render.IDrawable;
import xyz.eaker.etuilib.render.TextureSpec;
import xyz.eaker.etuilib.render.ThemeSlot;
import xyz.eaker.etuilib.render.IUICanvas;
import xyz.eaker.etuilib.render.UITheme;
import xyz.eaker.etuilib.widget.DynamicTabController;
import xyz.eaker.etuilib.widget.TabEntry;
import xyz.eaker.etuilib.widget.UI;
import xyz.eaker.etuilib.widget.WindowFrame;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThemeAndSeamTest {

    record DrawCall(String resourceId, int x, int y, int w, int h, int tint) {}

    private static IUICanvas recordingCanvas(UITheme theme, List<DrawCall> out) {
        return new IUICanvas() {
            @Override public UITheme theme() { return theme; }
            @Override public void fillRect(int x, int y, int width, int height, int argb) {}
            @Override public void drawBorder(int x, int y, int width, int height, int argb) {}
            @Override public void drawTexture(TextureSpec spec, int x, int y, int width, int height, int tintArgb) {
                out.add(new DrawCall(spec.resourceId(), x, y, width, height, tintArgb));
            }
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
        };
    }

    @Test
    void builtinThemesBindTexturesInheritAndSupportMultiplicativeTintAndCustomKeys() {
        assertEquals(39, UITheme.VANILLA.textures().size());
        assertEquals(39, UITheme.DARK.textures().size());
        assertEquals(39, UITheme.ENDLESS_TECH.textures().size());

        assertEquals(TextureSpec.Mode.UV, UITheme.VANILLA.texture(ThemeSlot.SCROLLBAR_THUMB).mode());
        assertEquals("etuilib:textures/gui/theme/scrollbar_thumb.png", UITheme.VANILLA.texture(ThemeSlot.SCROLLBAR_THUMB).resourceId());
        assertEquals("etuilib:textures/gui/theme/scrollbar_thumb_disabled.png", UITheme.VANILLA.texture(ThemeSlot.SCROLLBAR_THUMB_DISABLED).resourceId());
        assertEquals(12, UITheme.VANILLA.texture(ThemeSlot.SCROLLBAR_THUMB).textureWidth());
        assertEquals(15, UITheme.VANILLA.texture(ThemeSlot.SCROLLBAR_THUMB).textureHeight());
        assertEquals(0xFFFFFFFF, UITheme.DARK.tint(ThemeSlot.SCROLLBAR_THUMB));
        assertEquals(0xFFFFFFFF, UITheme.ENDLESS_TECH.tint(ThemeSlot.SCROLLBAR_THUMB));

        assertEquals(0xFFFFFFFF, UITheme.VANILLA.tint(ThemeSlot.PANEL));
        assertNotEquals(0xFFFFFFFF, UITheme.DARK.tint(ThemeSlot.PANEL));
        assertNotEquals(0xFFFFFFFF, UITheme.ENDLESS_TECH.tint(ThemeSlot.PANEL));

        // Child theme inherits parent textures and adds custom mod slot key
        TextureSpec customFluid = TextureSpec.sprite("endlesstech:gui/fluid_slot");
        UITheme copper = UITheme.builder("copper", "Copper")
                .parent(UITheme.VANILLA)
                .tintPanelGroup(0xFFD98C5F)
                .texture("endlesstech:fluid_slot", customFluid)
                .build();

        assertEquals(UITheme.VANILLA.texture(ThemeSlot.PANEL), copper.texture(ThemeSlot.PANEL));
        assertEquals(0xFFD98C5F, copper.tint(ThemeSlot.PANEL));
        assertEquals(0xFFD98C5F, copper.tint(ThemeSlot.INNER_CORNER_TR));
        assertEquals(customFluid, copper.texture("endlesstech:fluid_slot"));

        // Multiplicative tint math & UIElement ancestor tint inheritance
        assertEquals(0xFF4080FF, TextureSpec.multiplyArgb(0xFFFFFFFF, 0xFF4080FF));
        assertEquals(0xFF404040, TextureSpec.multiplyArgb(0xFF808080, 0xFF808080));

        UIElement child = new UIElement().tint(0xFF808080);
        UIElement parent = UI.column(child).tint(0xFF808080);
        assertEquals(0xFF404040, child.effectiveTint());
    }

    @Test
    void windowFrameRendersExactInnerCornerPatchesBasedOnFlushAlignment() {
        DynamicTabController tabs = new DynamicTabController(
                new TabEntry("left_tab", "Left", IDrawable.solid(0xFFFF0000), () -> UI.label("L")),
                new TabEntry("right_tab", "Right", IDrawable.solid(0xFF00FF00), () -> UI.label("R"))
        );

        UIElement scrollEar = UI.scrollBarEar(State.of(0f), 72);
        WindowFrame window = UI.window(w -> w
                .titleTab("标题")
                .topRightTabs(tabs)
                .rightAttachment(scrollEar, 24)
                .body(UI.column(c -> c.size(176, 166)))
        );

        UIRoot root = new UIRoot(window);
        root.setTheme(UITheme.ENDLESS_TECH);
        root.resize(400, 300);

        // Case 1: active tab is "right_tab" (flush on right edge, inset on left edge)
        tabs.select("right_tab");
        root.layoutIfNeeded();

        List<DrawCall> callsRight = new ArrayList<>();
        root.renderBase(recordingCanvas(UITheme.ENDLESS_TECH, callsRight));

        long tlCount1 = callsRight.stream().filter(c -> c.resourceId().endsWith("inner_corner_tl.png")).count();
        long trCount1 = callsRight.stream().filter(c -> c.resourceId().endsWith("inner_corner_tr.png")).count();
        long brCount1 = callsRight.stream().filter(c -> c.resourceId().endsWith("inner_corner_br.png")).count();

        // Expected:
        // - titleEar (flush left, inset right): 1x TR
        // - right_tab (inset left, flush right): 1x TL
        // - scrollEar (inset top & bottom): 1x TR + 1x BR
        assertEquals(1, tlCount1, "Flush-right active tab should only need left inner corner (TL)");
        assertEquals(2, trCount1, "Title ear right + scroll ear top should emit 2 TR inner corners");
        assertEquals(1, brCount1, "Scroll ear bottom should emit 1 BR inner corner");

        // All panel/corner textures should receive ENDLESS_TECH panel tint
        assertTrue(callsRight.stream()
                .filter(c -> c.resourceId().endsWith("inner_corner_tl.png"))
                .allMatch(c -> c.tint() == UITheme.ENDLESS_TECH.tint(ThemeSlot.INNER_CORNER_TL)));

        // Case 2: active tab is "left_tab" (inset on BOTH left and right edges)
        tabs.select("left_tab");
        root.layoutIfNeeded();

        List<DrawCall> callsLeft = new ArrayList<>();
        root.renderBase(recordingCanvas(UITheme.ENDLESS_TECH, callsLeft));

        long tlCount2 = callsLeft.stream().filter(c -> c.resourceId().endsWith("inner_corner_tl.png")).count();
        long trCount2 = callsLeft.stream().filter(c -> c.resourceId().endsWith("inner_corner_tr.png")).count();
        long brCount2 = callsLeft.stream().filter(c -> c.resourceId().endsWith("inner_corner_br.png")).count();

        // Expected: left_tab adds both TL and TR -> total TR becomes 3
        assertEquals(1, tlCount2);
        assertEquals(3, trCount2, "Middle/inset active tab must also emit right inner corner (TR)");
        assertEquals(1, brCount2);
    }

    @Test
    void windowFrameMultipleLeftEarsEmitSeamlessInnerCorners() {
        UIElement topLeftEar = UI.leftEar(new UIElement().size(18, 36));
        UIElement bottomLeftEar = UI.leftEar(new UIElement().size(18, 36));

        WindowFrame window = UI.window(w -> w
                .body(new UIElement().size(180, 140))
                .addLeftEar(topLeftEar, 0)         // flush top, inset bottom -> 1x BL
                .addLeftEarBottom(bottomLeftEar, 0) // inset top, flush bottom -> 1x TL
        );

        UIRoot root = new UIRoot(window);
        root.setTheme(UITheme.DARK);
        root.resize(400, 300);
        root.layoutIfNeeded();

        Rect panel = window.mainPanelRect();
        assertEquals(panel.x() - topLeftEar.globalRect().width() + 3, topLeftEar.globalRect().x());
        assertEquals(panel.y(), topLeftEar.globalRect().y());
        assertEquals(panel.bottom(), bottomLeftEar.globalRect().bottom());

        List<DrawCall> calls = new ArrayList<>();
        root.renderBase(recordingCanvas(UITheme.DARK, calls));

        long leftEarCalls = calls.stream().filter(c -> c.resourceId().endsWith("left_ear.png")).count();
        long tlCount = calls.stream().filter(c -> c.resourceId().endsWith("inner_corner_tl.png")).count();
        long blCount = calls.stream().filter(c -> c.resourceId().endsWith("inner_corner_bl.png")).count();

        assertEquals(2, leftEarCalls);
        assertEquals(1, tlCount, "Bottom-left ear (inset top) should emit 1 TL inner corner");
        assertEquals(1, blCount, "Top-left ear (inset bottom) should emit 1 BL inner corner");
    }

    @Test
    void windowFrameStandardLeftTabsSupportCustomSizeAndSeamlessInnerCorners() {
        DynamicTabController leftTabs = new DynamicTabController(
                new TabEntry("mod_a", "Mod A", IDrawable.solid(0xFF39C5BB), () -> new UIElement()),
                new TabEntry("mod_b", "Mod B", IDrawable.solid(0xFFE6A23C), () -> new UIElement())
        );

        WindowFrame window = UI.window(w -> w
                .body(new UIElement().size(200, 140))
                .leftTabSize(36, 32)
                .leftTabIconSize(24, 24)
                .leftTabGap(2)
                .leftTabOffsetY(6)
                .leftTabs(leftTabs)
        );

        UIRoot root = new UIRoot(window);
        root.setTheme(UITheme.VANILLA);
        root.resize(400, 300);
        root.layoutIfNeeded();

        Rect panel = window.mainPanelRect();
        Rect tabsRect = window.leftTabsRect();
        assertEquals(panel.x() - 36 + 3, tabsRect.x());
        assertEquals(panel.y() + 6, tabsRect.y());
        assertEquals(36, tabsRect.width());
        assertEquals(32 * 2 + 2, tabsRect.height());

        List<DrawCall> calls = new ArrayList<>();
        root.renderBase(recordingCanvas(UITheme.VANILLA, calls));

        long activeCalls = calls.stream().filter(c -> c.resourceId().endsWith("left_ear.png")).count();
        long inactiveCalls = calls.stream().filter(c -> c.resourceId().endsWith("tab_inactive.png")).count();
        long tlCount = calls.stream().filter(c -> c.resourceId().endsWith("inner_corner_tl.png")).count();
        long blCount = calls.stream().filter(c -> c.resourceId().endsWith("inner_corner_bl.png")).count();

        assertEquals(1, activeCalls);
        assertEquals(1, inactiveCalls);
        assertEquals(1, tlCount, "Inset active left tab should emit TL inner corner");
        assertEquals(1, blCount, "Inset active left tab should emit BL inner corner");
    }
}
