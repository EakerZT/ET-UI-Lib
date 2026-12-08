package xyz.eaker.etlib.ui.neoforge;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import xyz.eaker.etlib.api.ui.ETMenu;

/**
 * Client-only network bridge so common classes (like ETMenu) never directly load client classes on a dedicated server.
 */
public final class ClientNetworkBridge {

    private ClientNetworkBridge() {}

    public static void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }
}
