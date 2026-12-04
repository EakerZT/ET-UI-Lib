package xyz.eaker.etuilib.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.core.UIRoot;

/**
 * Standalone MC 26.1 Screen (without container inventory) hosting an ETUILib UIRoot.
 * Useful for configuration screens, machine settings, and built-in recipe/guide viewers.
 */
public abstract class ETScreen extends Screen implements IETUIScreen {

    protected UIRoot uiRoot;

    protected ETScreen(Component title) {
        super(title);
    }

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
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        if (uiRoot != null) {
            uiRoot.onMouseMove(mouseX, mouseY);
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
    public void tick() {
        super.tick();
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
