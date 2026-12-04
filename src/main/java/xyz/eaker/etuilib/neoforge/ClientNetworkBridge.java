package xyz.eaker.etuilib.neoforge;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client-only network bridge so common classes (like ETMenu) never directly load client classes on a dedicated server.
 */
final class ClientNetworkBridge {

    private ClientNetworkBridge() {}

    static void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }
}
