package xyz.eaker.etuilib.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(ETUILibMod.MOD_ID)
public class ETUILibMod {

    public static final String MOD_ID = "etuilib";

    public ETUILibMod(IEventBus modBus) {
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
