package xyz.eaker.etlib.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import xyz.eaker.etlib.api.ui.ETClientOverlayManager;
import xyz.eaker.etlib.api.ui.ETThemeManager;
import xyz.eaker.etlib.ui.neoforge.ETDynamicScreen;

/**
 * Client-only mod entrypoint registering the theme reload listener, global overlay host,
 * and the built-in {@link ETDynamicScreen} for {@link ETLibMod#DYNAMIC_MENU}.
 */
@Mod(value = ETLibMod.MOD_ID, dist = Dist.CLIENT)
public class ETLibClientMod {

    public ETLibClientMod(IEventBus modBus) {
        modBus.addListener(this::onAddReloadListeners);
        modBus.addListener(this::onRegisterMenuScreens);
        ETClientOverlayManager.registerEvents(NeoForge.EVENT_BUS);
    }

    private void onAddReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(ETThemeManager.LISTENER_ID, ETThemeManager.INSTANCE);
    }

    private void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ETLibMod.DYNAMIC_MENU.get(), ETDynamicScreen::new);
    }
}
