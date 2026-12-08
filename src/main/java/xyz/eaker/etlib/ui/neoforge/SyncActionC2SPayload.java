package xyz.eaker.etlib.ui.neoforge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import xyz.eaker.etlib.api.ui.ETMenu;
import xyz.eaker.etlib.neoforge.ETLibMod;

/**
 * Client -> Server semantic action / RPC payload for SyncManager.
 */
public record SyncActionC2SPayload(int containerId, String key, byte[] data) implements CustomPacketPayload {

    public static final Type<SyncActionC2SPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(ETLibMod.MOD_ID, "sync_action_c2s"));

    public static final StreamCodec<FriendlyByteBuf, SyncActionC2SPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncActionC2SPayload::containerId,
            ByteBufCodecs.STRING_UTF8, SyncActionC2SPayload::key,
            ByteBufCodecs.BYTE_ARRAY, SyncActionC2SPayload::data,
            SyncActionC2SPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(SyncActionC2SPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.containerMenu instanceof ETMenu menu && menu.containerId == payload.containerId()) {
                menu.syncManager().receiveFromClient(payload.key(), payload.data());
            }
        });
    }
}
