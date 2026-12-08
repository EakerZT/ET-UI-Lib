package xyz.eaker.etlib.ui;

import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.render.IUICanvas;
import xyz.eaker.etlib.ui.render.TextureSpec;
import xyz.eaker.etlib.ui.render.ThemeSlot;
import xyz.eaker.etlib.ui.render.UITheme;
import xyz.eaker.etlib.ui.sync.ISyncCodec;
import xyz.eaker.etlib.ui.sync.ISyncTransport;
import xyz.eaker.etlib.ui.sync.SyncManager;
import xyz.eaker.etlib.ui.sync.SyncValue;
import xyz.eaker.etlib.ui.widget.FluidSlotWidget;
import xyz.eaker.etlib.ui.widget.GhostFluidSlot;
import xyz.eaker.etlib.ui.widget.NumberField;
import xyz.eaker.etlib.api.ui.ETUI;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NumberFieldAndFluidThemeTest {

    private static final int KEY_ESCAPE = 256;
    private static final int KEY_ENTER = 257;
    private static final int KEY_DOWN = 264;
    private static final int KEY_UP = 265;

    private static SyncManager[] linkedPair() {
        SyncManager[] pair = new SyncManager[2];
        pair[0] = new SyncManager(false, new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) { pair[1].receiveFromServer(key, payload); }
            @Override public void sendToServer(String key, byte[] payload) {}
        });
        pair[1] = new SyncManager(true, new ISyncTransport() {
            @Override public void sendToClient(String key, byte[] payload) {}
            @Override public void sendToServer(String key, byte[] payload) { pair[0].receiveFromClient(key, payload); }
        });
        return pair;
    }

    @Test
    void fluidSlotThemeRegisteredAcrossBuiltins() {
        assertNotNull(UITheme.VANILLA.texture(ThemeSlot.FLUID_SLOT));
        assertEquals("etlib:textures/gui/theme/fluid_slot.png", UITheme.VANILLA.texture(ThemeSlot.FLUID_SLOT).resourceId());
        assertEquals(18, UITheme.VANILLA.texture(ThemeSlot.FLUID_SLOT).textureWidth());
        assertEquals(0xFF444A56, UITheme.DARK.tint(ThemeSlot.FLUID_SLOT));
        assertEquals(0xFF2B4057, UITheme.ENDLESS_TECH.tint(ThemeSlot.FLUID_SLOT));

        FluidSlotWidget<Object> tank = ETUI.fluidSlot(() -> null, () -> 0L, () -> 1000L);
        GhostFluidSlot<Object> ghost = ETUI.ghostFluidSlot(() -> null, f -> {});
        assertNotNull(tank);
        assertNotNull(ghost);
        assertFalse(UITheme.VANILLA.fluidShowUnit());
        assertTrue(UITheme.VANILLA.fluidFormatAmount());
    }

    private static IUICanvas textRecordingCanvas(UITheme theme, List<String> drawnTexts) {
        return new IUICanvas() {
            @Override public UITheme theme() { return theme; }
            @Override public void fillRect(int x, int y, int width, int height, int argb) {}
            @Override public void drawBorder(int x, int y, int width, int height, int argb) {}
            @Override public void drawTexture(TextureSpec spec, int x, int y, int width, int height, int tintArgb) {}
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { drawnTexts.add(text); }
            @Override public int measureTextWidth(String text) { return text.length() * 6; }
            @Override public int fontHeight() { return 9; }
            @Override public void pushScissor(Rect rect) {}
            @Override public void popScissor() {}
            @Override public void pushTranslate(int dx, int dy) {}
            @Override public void popTranslate() {}
        };
    }

    @Test
    void fluidSlotInheritsThemeDisplayFlagsAndAllowsPerSlotOverride() {
        UITheme themeWithUnitRaw = UITheme.builder("test:unit_raw", "Unit Raw")
                .parent(UITheme.VANILLA)
                .flagByName("fluidShowUnit", true)
                .flagByName("fluidFormatAmount", false)
                .build();
        UITheme childTheme = UITheme.builder("test:child", "Child")
                .parent(themeWithUnitRaw)
                .build();
        assertTrue(childTheme.fluidShowUnit());
        assertFalse(childTheme.fluidFormatAmount());

        FluidSlotWidget<String> inheritedSlot = ETUI.fluidSlot(() -> "water", () -> 2_500L, () -> 16_000L);
        FluidSlotWidget<String> overrideSlot = ETUI.fluidSlot(() -> "water", () -> 2_500L, () -> 16_000L)
                .showUnit(false)
                .formatAmount(true);

        UIRoot root = new UIRoot(ETUI.row(inheritedSlot, overrideSlot));
        root.resize(100, 40);
        root.layoutIfNeeded();

        // Default VANILLA theme: showUnit=false, formatAmount=true -> both render "2.5K"
        List<String> vanillaTexts = new ArrayList<>();
        root.renderBase(textRecordingCanvas(UITheme.VANILLA, vanillaTexts));
        assertEquals(List.of("2.5K", "2.5K"), vanillaTexts);

        // Custom theme (showUnit=true, formatAmount=false): inheritedSlot uses theme -> "2500mB", overrideSlot keeps "2.5K"
        List<String> customTexts = new ArrayList<>();
        root.renderBase(textRecordingCanvas(childTheme, customTexts));
        assertEquals(List.of("2500mB", "2.5K"), customTexts);
    }

    @Test
    void numberFieldPreservesDraftWhileFocusedClampsOnCommitAndSteps() {
        SyncManager[] pair = linkedPair();
        SyncManager server = pair[0];
        SyncManager client = pair[1];

        AtomicInteger serverVal = new AtomicInteger(10);
        server.syncValue("amp", SyncValue.readWrite(ISyncCodec.INT, 10, serverVal::get, serverVal::set));
        SyncValue<Integer> clientSync = client.syncValue("amp", SyncValue.readWrite(ISyncCodec.INT, 10, () -> 0, v -> {}));
        server.broadcastChanges();

        NumberField field = ETUI.intField(clientSync).range(0, 64).step(4);
        UIRoot root = new UIRoot(ETUI.column(field));
        root.resize(120, 40);
        root.layoutIfNeeded();

        assertEquals("10", field.textState().peek());

        // While unfocused, server updates reflect into the text field
        serverVal.set(16);
        server.broadcastChanges();
        assertEquals("16", field.textState().peek());

        // While focused, periodic server sync must NOT clobber user's in-progress draft
        root.setFocused(field);
        field.textState().set("99");
        serverVal.set(20);
        server.broadcastChanges();
        assertEquals("99", field.textState().peek());

        // Blur clamps "99" -> 64 and commits to server
        root.setFocused(null);
        server.broadcastChanges();
        assertEquals(64, serverVal.get());
        assertEquals("64", field.textState().peek());

        // Escape restores authoritative value without committing
        root.setFocused(field);
        field.textState().set("12");
        root.onKeyDown(KEY_ESCAPE, 0, 0);
        assertEquals(64, serverVal.get());
        assertEquals("64", field.textState().peek());

        // Up/Down keys step by 4 (and clamp)
        root.setFocused(field);
        root.onKeyDown(KEY_DOWN, 0, 0);
        server.broadcastChanges();
        assertEquals(60, serverVal.get());
        assertEquals("60", field.textState().peek());

        root.onKeyDown(KEY_UP, 0, 0);
        server.broadcastChanges();
        assertEquals(64, serverVal.get());

        // Enter commits explicitly
        field.textState().set("32");
        root.onKeyDown(KEY_ENTER, 0, 0);
        server.broadcastChanges();
        assertEquals(32, serverVal.get());

        // Invalid empty draft on blur restores authoritative value instead of committing
        field.textState().set("");
        root.setFocused(null);
        assertEquals(32, serverVal.get());
        assertEquals("32", field.textState().peek());
    }
}
