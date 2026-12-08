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
 * Server -> Client state delta payload for SyncManager.
 */
public record SyncValueS2CPayload(int containerId, String key, byte[] data) implements CustomPacketPayload {

    public static final Type<SyncValueS2CPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(ETLibMod.MOD_ID, "sync_value_s2c"));

    public static final StreamCodec<FriendlyByteBuf, SyncValueS2CPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncValueS2CPayload::containerId,
            ByteBufCodecs.STRING_UTF8, SyncValueS2CPayload::key,
            ByteBufCodecs.BYTE_ARRAY, SyncValueS2CPayload::data,
            SyncValueS2CPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncValueS2CPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.containerMenu instanceof ETMenu menu && menu.containerId == payload.containerId()) {
                menu.syncManager().receiveFromServer(payload.key(), payload.data());
            }
        });
    }
}
