package xyz.eaker.etuilib.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

/**
 * Built-in {@link ETUIFactory} for {@link BlockEntity} instances implementing
 * {@link IETUIHolder} (or {@link IETUIBaseHolder}{@code <PosUIData>}).
 */
public final class BlockEntityUIFactory extends ETUIFactory<PosUIData> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(ETUIMod.MOD_ID, "block_entity");
    public static final BlockEntityUIFactory INSTANCE = new BlockEntityUIFactory();

    private BlockEntityUIFactory() {
        super(ID);
    }

    @Override
    public void writeData(PosUIData data, RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(data.pos());
    }

    @Override
    public PosUIData readData(Player player, RegistryFriendlyByteBuf buf) {
        return new PosUIData(player, buf.readBlockPos());
    }

    @Override
    @SuppressWarnings("unchecked")
    public IETUIBaseHolder<PosUIData> resolveHolder(PosUIData data) {
        BlockEntity be = data.blockEntity();
        if (be instanceof IETUIHolder holder) {
            return holder;
        }
        if (be instanceof IETUIBaseHolder<?> holder) {
            return (IETUIBaseHolder<PosUIData>) holder;
        }
        return null;
    }

    public void open(ServerPlayer player, BlockPos pos) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(pos, "pos");
        open(player, new PosUIData(player, pos));
    }

    public boolean open(Player player, BlockPos pos) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, pos);
            return true;
        }
        return false;
    }

    public void open(ServerPlayer player, BlockEntity blockEntity) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(blockEntity, "blockEntity");
        if (blockEntity.isRemoved()) {
            throw new IllegalArgumentException("Cannot open UI for a removed BlockEntity");
        }
        if (blockEntity.getLevel() != player.level()) {
            throw new IllegalArgumentException("BlockEntity must be in the same level as the player");
        }
        open(player, blockEntity.getBlockPos());
    }

    public boolean open(Player player, BlockEntity blockEntity) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, blockEntity);
            return true;
        }
        return false;
    }
}
