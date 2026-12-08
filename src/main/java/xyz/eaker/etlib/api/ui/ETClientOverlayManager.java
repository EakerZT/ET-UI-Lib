package xyz.eaker.etlib.api.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent;
import xyz.eaker.etlib.ui.core.IGhostDropTarget;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.layout.Stack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Global client-side overlay host that attaches ETLib overlays (such as a JIV recipe/bookmark
 * sidebar) onto ANY Minecraft {@link Screen} — including vanilla crafting/chest/inventory screens,
 * third-party mod screens, and ETLib screens — with zero Mixins.
 */
public final class ETClientOverlayManager {

    @FunctionalInterface
    public interface IScreenOverlayProvider {
        /**
         * Builds an overlay root element for the given screen, or returns {@code null} if this
         * overlay should not be displayed on that screen.
         */
        UIElement createOverlay(OverlayContext context);
    }

    public static final class OverlayContext {
        private final Screen hostScreen;
        private UIRoot overlayRoot;

        OverlayContext(Screen hostScreen) {
            this.hostScreen = hostScreen;
        }

        void bindOverlayRoot(UIRoot root) {
            this.overlayRoot = root;
        }

        public Screen hostScreen() {
            return hostScreen;
        }

        public UIRoot overlayRoot() {
            return overlayRoot;
        }

        public int screenWidth() {
            return hostScreen.width;
        }

        public int screenHeight() {
            return hostScreen.height;
        }

        /**
         * Queries currently occupied rectangles of the host screen (works for all {@link IETUIScreen}s
         * and vanilla/third-party {@link AbstractContainerScreen}s).
         */
        public List<Rect> hostOccupiedRects() {
            return ETClientOverlayManager.hostOccupiedRects(hostScreen);
        }

        /**
         * Queries the resource currently hovered on the host screen (ETLib {@code IResourceHoverable}
         * or vanilla {@code AbstractContainerScreen#getSlotUnderMouse()}).
         */
        public Object hoveredHostResource() {
            return ETClientOverlayManager.hoveredHostResource(hostScreen);
        }

        /**
         * Queries all visible {@link IGhostDropTarget}s on the host screen for cross-root drag-and-drop.
         */
        public List<IGhostDropTarget> hostGhostDropTargets() {
            return ETClientOverlayManager.hostGhostDropTargets(hostScreen);
        }
    }

    /**
     * Queries currently occupied rectangles of any Minecraft {@link Screen}
     * (supports {@link IETUIScreen} and falls back to {@link AbstractContainerScreen}).
     */
    public static List<Rect> hostOccupiedRects(Screen hostScreen) {
        if (hostScreen instanceof IETUIScreen et && et.uiRoot() != null) {
            return et.uiRoot().occupiedRects();
        }
        if (hostScreen instanceof AbstractContainerScreen<?> cs) {
            int w = cs.getImageWidth();
            int h = cs.getImageHeight();
            if (w > 0 && h > 0) {
                return List.of(new Rect(cs.getLeftPos(), cs.getTopPos(), w, h));
            }
        }
        return List.of();
    }

    /**
     * Queries the resource currently hovered on any Minecraft {@link Screen}
     * (ETLib {@code IResourceHoverable} or vanilla {@link AbstractContainerScreen#getHoveredSlot()}).
     */
    public static Object hoveredHostResource(Screen hostScreen) {
        if (hostScreen instanceof IETUIScreen et && et.uiRoot() != null) {
            Object res = et.uiRoot().hoveredResource();
            if (res != null) return res;
        }
        if (hostScreen instanceof AbstractContainerScreen<?> cs) {
            Slot slot = cs.getHoveredSlot();
            if (slot != null && slot.hasItem()) {
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty()) return stack;
            }
        }
        return null;
    }

    /**
     * Queries all visible {@link IGhostDropTarget}s on any {@link IETUIScreen}.
     */
    public static List<IGhostDropTarget> hostGhostDropTargets(Screen hostScreen) {
        if (hostScreen instanceof IETUIScreen et && et.uiRoot() != null) {
            return et.uiRoot().ghostDropTargets();
        }
        return List.of();
    }

    public static final ETClientOverlayManager INSTANCE = new ETClientOverlayManager();

    private final List<IScreenOverlayProvider> providers = new CopyOnWriteArrayList<>();
    private Screen activeScreen;
    private UIRoot activeOverlayRoot;

    private ETClientOverlayManager() {}

    public Runnable registerOverlay(IScreenOverlayProvider provider) {
        Objects.requireNonNull(provider, "provider must not be null");
        providers.add(provider);
        return () -> providers.remove(provider);
    }

    public UIRoot activeOverlayRoot() {
        return activeOverlayRoot;
    }

    public static void registerEvents(IEventBus forgeBus) {
        INSTANCE.bindEvents(forgeBus);
    }

    private void bindEvents(IEventBus forgeBus) {
        forgeBus.addListener(this::onScreenInitPost);
        forgeBus.addListener(this::onScreenRenderPost);
        forgeBus.addListener(this::onMousePressedPre);
        forgeBus.addListener(this::onMouseDraggedPre);
        forgeBus.addListener(this::onMouseReleasedPre);
        forgeBus.addListener(this::onMouseScrolledPre);
        forgeBus.addListener(this::onKeyPressedPre);
        forgeBus.addListener(this::onCharTypedPre);
        forgeBus.addListener(this::onScreenClosing);
    }

    private void disposeActive() {
        if (activeOverlayRoot != null) {
            activeOverlayRoot.dispose();
            activeOverlayRoot = null;
        }
        activeScreen = null;
    }

    private void onScreenInitPost(ScreenEvent.Init.Post event) {
        disposeActive();
        if (providers.isEmpty()) return;

        Screen screen = event.getScreen();
        OverlayContext ctx = new OverlayContext(screen);
        List<UIElement> layers = new ArrayList<>();
        for (IScreenOverlayProvider provider : providers) {
            UIElement overlay = provider.createOverlay(ctx);
            if (overlay != null) {
                layers.add(overlay);
            }
        }
        if (layers.isEmpty()) return;

        Stack container = new Stack();
        container.hitTestable(false);
        for (UIElement layer : layers) {
            container.addChild(layer);
        }

        Minecraft mc = Minecraft.getInstance();
        UIRoot root = new UIRoot(container);
        ctx.bindOverlayRoot(root);
        root.setTextMeasurer(mc.font::width, mc.font.lineHeight);
        root.setClickSoundPlayer(() ->
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)));
        root.setClipboard(
                () -> mc.keyboardHandler.getClipboard(),
                s -> mc.keyboardHandler.setClipboard(s)
        );
        root.setExternalDropTargetsSupplier(ctx::hostGhostDropTargets);
        root.resize(screen.width, screen.height);
        root.layoutIfNeeded();

        this.activeScreen = screen;
        this.activeOverlayRoot = root;
    }

    private void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        activeOverlayRoot.resize(event.getScreen().width, event.getScreen().height);
        activeOverlayRoot.onMouseMove(event.getMouseX(), event.getMouseY());
        graphics.nextStratum();
        GuiGraphicsCanvas canvas = new GuiGraphicsCanvas(graphics, mc.font, activeOverlayRoot.theme());
        activeOverlayRoot.render(canvas);
    }

    private void onMousePressedPre(ScreenEvent.MouseButtonPressed.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        var mbe = event.getMouseButtonEvent();
        if (activeOverlayRoot.onMouseDown(mbe.x(), mbe.y(), mbe.button(), mbe.modifiers())) {
            event.setCanceled(true);
        }
    }

    private void onMouseDraggedPre(ScreenEvent.MouseDragged.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        var mbe = event.getMouseButtonEvent();
        if (activeOverlayRoot.onMouseDrag(mbe.x(), mbe.y(), event.getDragX(), event.getDragY(), mbe.button(), mbe.modifiers())) {
            event.setCanceled(true);
        }
    }

    private void onMouseReleasedPre(ScreenEvent.MouseButtonReleased.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        var mbe = event.getMouseButtonEvent();
        if (activeOverlayRoot.onMouseUp(mbe.x(), mbe.y(), mbe.button(), mbe.modifiers())) {
            event.setCanceled(true);
        }
    }

    private void onMouseScrolledPre(ScreenEvent.MouseScrolled.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        if (activeOverlayRoot.onMouseScroll(event.getMouseX(), event.getMouseY(), event.getScrollDeltaX(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    private void onKeyPressedPre(ScreenEvent.KeyPressed.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        if (activeOverlayRoot.onKeyDown(event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
            return;
        }
        // While typing into an overlay search box, block underlying inventory close ('E') / hotbar keys
        if (activeOverlayRoot.focusedElement() != null && event.getKeyCode() != 256) {
            event.setCanceled(true);
        }
    }

    private void onCharTypedPre(ScreenEvent.CharacterTyped.Pre event) {
        if (activeOverlayRoot == null || event.getScreen() != activeScreen) return;
        if (activeOverlayRoot.onCharTyped((char) event.getCodePoint(), 0)) {
            event.setCanceled(true);
        }
    }

    private void onScreenClosing(ScreenEvent.Closing event) {
        if (event.getScreen() == activeScreen) {
            disposeActive();
        }
    }
}
