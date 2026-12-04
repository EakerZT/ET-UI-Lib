package xyz.eaker.etuilib.neoforge;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import xyz.eaker.etuilib.core.UIElement;
import xyz.eaker.etuilib.render.UITheme;
import xyz.eaker.etuilib.widget.UI;

/**
 * Single generic {@link ETContainerScreen} automatically bound to {@link ETUIMod#DYNAMIC_MENU}
 * by {@link ETUIClientMod}. Renders the {@link UIElement} tree built by {@link ETDynamicMenu}.
 */
public final class ETDynamicScreen extends ETContainerScreen<ETDynamicMenu> {

    public ETDynamicScreen(ETDynamicMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected UIElement buildUI() {
        UIElement root = menu.builtUI();
        return root != null ? root : UI.column();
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
