package xyz.eaker.etlib.neoforge;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import xyz.eaker.etlib.manager.network.ChunkSyncBatchS2CPayload;
import xyz.eaker.etlib.manager.network.ETChunkSyncBatcher;
import xyz.eaker.etlib.ui.neoforge.ETDynamicMenu;
import xyz.eaker.etlib.ui.neoforge.SyncActionC2SPayload;
import xyz.eaker.etlib.ui.neoforge.SyncValueS2CPayload;

@Mod(ETLibMod.MOD_ID)
public class ETLibMod {

    public static final String MOD_ID = "etlib";

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<ETDynamicMenu>> DYNAMIC_MENU =
            MENUS.register("dynamic_ui", () -> IMenuTypeExtension.create(ETDynamicMenu::fromNetwork));

    public ETLibMod(IEventBus modBus) {
        MENUS.register(modBus);
        modBus.addListener(this::onRegisterPayloads);
        NeoForge.EVENT_BUS.addListener(ETChunkSyncBatcher::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(ETChunkSyncBatcher::onLevelUnload);
    }

    private void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                SyncValueS2CPayload.TYPE,
                SyncValueS2CPayload.STREAM_CODEC,
                SyncValueS2CPayload::handleClient
        );
        registrar.playToServer(
                SyncActionC2SPayload.TYPE,
                SyncActionC2SPayload.STREAM_CODEC,
                SyncActionC2SPayload::handleServer
        );
        registrar.playToClient(
                ChunkSyncBatchS2CPayload.TYPE,
                ChunkSyncBatchS2CPayload.STREAM_CODEC,
                ChunkSyncBatchS2CPayload::handleClient
        );
    }
}
