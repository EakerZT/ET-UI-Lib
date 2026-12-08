package xyz.eaker.etlib.api.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import xyz.eaker.etlib.ui.core.OverlayEntry;
import xyz.eaker.etlib.ui.core.OverlayLayer;
import xyz.eaker.etlib.ui.core.Rect;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.core.UIRoot;
import xyz.eaker.etlib.ui.widget.SlotWidget;
import xyz.eaker.etlib.ui.widget.WindowFrame;

import java.util.HashSet;
import java.util.Set;

/**
 * Base MC 26.1 AbstractContainerScreen hosting an ETLib UIRoot.
 *
 * Render layering:
 * 1. extractBackground -> uiRoot.renderBase(...) (WindowFrame, tabs, scroll ears, widgets)
 * 2. AbstractContainerScreen.extractContents -> vanilla active container slots & items
 * 3. extractRenderState (post-super, new stratum) -> uiRoot.renderOverlays(...) (SidePanel, Popover, Modal, Tooltips)
 */
public abstract class ETContainerScreen<T extends ETMenu> extends AbstractContainerScreen<T> implements IETUIScreen {

    protected UIRoot uiRoot;

    protected ETContainerScreen(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    /**
     * Build the declarative UI tree for this container screen.
     */
    protected abstract UIElement buildUI();

    @Override
    public UIRoot uiRoot() {
        return uiRoot;
    }

    @Override
    protected void init() {
        super.init();
        if (this.uiRoot == null) {
            this.uiRoot = new UIRoot(buildUI());
            this.uiRoot.setOnAfterLayout(this::syncSlotsFromLayout);
            this.uiRoot.setClickSoundPlayer(() ->
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)));
            this.uiRoot.setClipboard(
                    () -> Minecraft.getInstance().keyboardHandler.getClipboard(),
                    s -> Minecraft.getInstance().keyboardHandler.setClipboard(s)
            );
        }
        this.uiRoot.setTextMeasurer(this.font::width, this.font.lineHeight);
        this.uiRoot.setRichTextSupport(
                obj -> GuiGraphicsCanvas.measureWidth(this.font, obj),
                (obj, maxW) -> GuiGraphicsCanvas.splitText(this.font, obj, maxW)
        );
        this.uiRoot.resize(this.width, this.height);
        this.uiRoot.layoutIfNeeded();
        syncSlotsFromLayout();
    }

    /**
     * Returns the current main panel rectangle (derived from the root {@link WindowFrame} when
     * present, or the vanilla {@code leftPos/topPos/imageWidth/imageHeight} bounds otherwise).
     */
    public Rect mainPanelRect() {
        if (uiRoot != null && uiRoot.baseContent() instanceof WindowFrame frame) {
            Rect panel = frame.mainPanelRect();
            if (panel.width() > 0 && panel.height() > 0) {
                return panel;
            }
        }
        return new Rect(this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
    }

    protected void syncWindowFrameOrigin() {
        if (uiRoot != null && uiRoot.baseContent() instanceof WindowFrame frame) {
            Rect panel = frame.mainPanelRect();
            if (panel.width() > 0 && panel.height() > 0) {
                this.leftPos = panel.x();
                this.topPos = panel.y();
                this.imageWidth = panel.width();
                this.imageHeight = panel.height();
            }
        }
    }

    /**
     * Automatically aligns all backing {@link ETSlot} positions and clip-bounds active flags
     * from the mounted {@link SlotWidget} nodes in the UI tree after every layout pass.
     */
    protected void syncSlotsFromLayout() {
        if (uiRoot == null) return;
        syncWindowFrameOrigin();

        Set<ETSlot> visibleSlots = new HashSet<>();
        collectAndSyncSlotWidgets(uiRoot.baseContent(), visibleSlots);
        for (OverlayLayer layer : OverlayLayer.values()) {
            for (OverlayEntry entry : uiRoot.overlays().entries(layer)) {
                collectAndSyncSlotWidgets(entry.content(), visibleSlots);
            }
        }

        // Any ETSlot not currently represented by a visible in-clip SlotWidget becomes client-inactive
        for (Slot slot : this.menu.slots) {
            if (slot instanceof ETSlot etSlot && !visibleSlots.contains(etSlot)) {
                etSlot.setClientLayoutActive(false);
                etSlot.moveOffscreen();
            }
        }
    }

    private void collectAndSyncSlotWidgets(UIElement node, Set<ETSlot> visibleSlots) {
        if (node == null || !node.isVisible()) return;
        if (node instanceof SlotWidget widget) {
            ETSlot slot = resolveSlot(widget);
            if (slot != null) {
                widget.bindResourceSupplier(() -> slot.hasItem() ? slot.getItem() : null);
                if (widget.isWithinClipBounds()) {
                    Rect r = widget.globalRect();
                    slot.setPosition(r.x() - this.leftPos + 1, r.y() - this.topPos + 1);
                    slot.setClientLayoutActive(true);
                    visibleSlots.add(slot);
                } else {
                    slot.setClientLayoutActive(false);
                    slot.moveOffscreen();
                }
            }
        }
        for (UIElement child : node.children()) {
            collectAndSyncSlotWidgets(child, visibleSlots);
        }
    }

    private ETSlot resolveSlot(SlotWidget widget) {
        if (widget.slotKey() != null && !widget.slotKey().isEmpty()) {
            return this.menu.slotByKey(widget.slotKey());
        }
        int idx = widget.slotIndex();
        if (idx >= 0 && idx < this.menu.slots.size() && this.menu.slots.get(idx) instanceof ETSlot etSlot) {
            return etSlot;
        }
        return null;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        if (uiRoot != null) {
            uiRoot.onMouseMove(mouseX, mouseY);
            uiRoot.layoutIfNeeded();
            uiRoot.renderBase(new GuiGraphicsCanvas(graphics, this.font, uiRoot.theme()));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (uiRoot != null) {
            graphics.nextStratum();
            uiRoot.renderOverlays(new GuiGraphicsCanvas(graphics, this.font, uiRoot.theme()));
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Labels are rendered declaratively by UIRoot (Title ear / Label widgets)
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Prevent underlying vanilla slot tooltips from bleeding through active overlays
        if (uiRoot != null && uiRoot.hasOverlayAt(mouseX, mouseY)) {
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
        // Treat protruding attachments (tabs, scroll ears, toolbars) and overlays as inside the UI
        if (uiRoot != null && (uiRoot.hasOverlayAt(mx, my) || uiRoot.hitTest(mx, my) != null)) {
            return false;
        }
        return super.hasClickedOutside(mx, my, xo, yo);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (uiRoot != null) {
            uiRoot.tick();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (uiRoot != null && uiRoot.onMouseDown(event.x(), event.y(), event.button(), event.modifiers(), doubleClick)) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (uiRoot != null && uiRoot.onMouseDrag(event.x(), event.y(), dx, dy, event.button(), event.modifiers())) {
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (uiRoot != null && uiRoot.onMouseUp(event.x(), event.y(), event.button(), event.modifiers())) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (uiRoot != null && uiRoot.onMouseScroll(mouseX, mouseY, deltaX, deltaY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (uiRoot != null) {
            if (uiRoot.onKeyDown(event.key(), event.scancode(), event.modifiers())) {
                return true;
            }
            // While typing into a focused widget (e.g. TextField), block inventory close ('E') / hotbar keys
            if (uiRoot.focusedElement() != null && !event.isEscape()) {
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (uiRoot != null && uiRoot.onKeyUp(event.key(), event.scancode(), event.modifiers())) {
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (uiRoot != null && uiRoot.onCharTyped((char) event.codepoint(), 0)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        if (uiRoot != null) {
            uiRoot.dispose();
            uiRoot = null;
        }
        super.removed();
    }
}
