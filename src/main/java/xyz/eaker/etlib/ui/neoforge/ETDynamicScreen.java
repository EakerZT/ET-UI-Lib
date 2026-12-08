package xyz.eaker.etlib.ui.neoforge;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import xyz.eaker.etlib.ui.core.UIElement;
import xyz.eaker.etlib.ui.render.UITheme;
import xyz.eaker.etlib.api.ui.ETUI;
import xyz.eaker.etlib.api.ui.ETContainerScreen;
import xyz.eaker.etlib.neoforge.ETLibClientMod;
import xyz.eaker.etlib.neoforge.ETLibMod;

/**
 * Single generic {@link ETContainerScreen} automatically bound to {@link ETLibMod#DYNAMIC_MENU}
 * by {@link ETLibClientMod}. Renders the {@link UIElement} tree built by {@link ETDynamicMenu}.
 */
public final class ETDynamicScreen extends ETContainerScreen<ETDynamicMenu> {

    public ETDynamicScreen(ETDynamicMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected UIElement buildUI() {
        UIElement root = menu.builtUI();
        return root != null ? root : ETUI.column();
    }

    @Override
    protected void init() {
        super.init();
        UITheme theme = menu.theme();
        if (theme != null && this.uiRoot != null) {
            this.uiRoot.setTheme(theme);
        }
    }
}
