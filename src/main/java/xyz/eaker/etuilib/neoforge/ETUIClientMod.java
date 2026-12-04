package xyz.eaker.etuilib.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only mod entrypoint registering the theme reload listener, global overlay host,
 * and the built-in {@link ETDynamicScreen} for {@link ETUIMod#DYNAMIC_MENU}.
 */
@Mod(value = ETUIMod.MOD_ID, dist = Dist.CLIENT)
public class ETUIClientMod {

    public ETUIClientMod(IEventBus modBus) {
        modBus.addListener(this::onAddReloadListeners);
        modBus.addListener(this::onRegisterMenuScreens);
        ClientOverlayManager.registerEvents(NeoForge.EVENT_BUS);
    }

    private void onAddReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(ThemeManager.LISTENER_ID, ThemeManager.INSTANCE);
    }

    private void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ETUIMod.DYNAMIC_MENU.get(), ETDynamicScreen::new);
    }
}
