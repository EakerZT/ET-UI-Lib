package xyz.eaker.etuilib.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only mod entrypoint registering the theme reload listener and global overlay host.
 */
@Mod(value = ETUILibMod.MOD_ID, dist = Dist.CLIENT)
public class ETUILibClientMod {

    public ETUILibClientMod(IEventBus modBus) {
        modBus.addListener(this::onAddReloadListeners);
        ClientOverlayManager.registerEvents(NeoForge.EVENT_BUS);
    }

    private void onAddReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(ThemeManager.LISTENER_ID, ThemeManager.INSTANCE);
    }
}
