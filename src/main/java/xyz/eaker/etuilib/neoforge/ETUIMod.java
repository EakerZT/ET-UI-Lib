package xyz.eaker.etuilib.neoforge;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ETUIMod.MOD_ID)
public class ETUIMod {

    public static final String MOD_ID = "etuilib";

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<ETDynamicMenu>> DYNAMIC_MENU =
            MENUS.register("dynamic_ui", () -> IMenuTypeExtension.create(ETDynamicMenu::fromNetwork));

    public ETUIMod(IEventBus modBus) {
        MENUS.register(modBus);
        modBus.addListener(this::onRegisterPayloads);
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
    }
}
