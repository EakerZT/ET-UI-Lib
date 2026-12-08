package xyz.eaker.etlib.api.ui;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;
import xyz.eaker.etlib.neoforge.ETLibMod;

/**
 * Built-in {@link ETUIFactory} for {@link BlockEntity} instances implementing
 * {@link IETUIHolder} (or {@link IETUIBaseHolder}{@code <ETPosUIData>}).
 */
public final class ETBlockEntityUIFactory extends ETUIFactory<ETPosUIData> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(ETLibMod.MOD_ID, "block_entity");
    public static final ETBlockEntityUIFactory INSTANCE = new ETBlockEntityUIFactory();

    private ETBlockEntityUIFactory() {
        super(ID);
    }

    @Override
    public void writeData(ETPosUIData data, RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(data.pos());
        Direction side = data.side();
        buf.writeByte(side != null ? side.get3DDataValue() : -1);
        CompoundTag extra = data.extra();
        if (extra != null && !extra.isEmpty()) {
            buf.writeBoolean(true);
            buf.writeNbt(extra);
        } else {
            buf.writeBoolean(false);
        }
    }

    @Override
    public ETPosUIData readData(Player player, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int sideByte = buf.readByte();
        Direction side = (sideByte >= 0 && sideByte < 6) ? Direction.from3DDataValue(sideByte) : null;
        CompoundTag extra = buf.readBoolean() ? buf.readNbt() : new CompoundTag();
        return new ETPosUIData(player, pos, side, extra);
    }

    @Override
    @SuppressWarnings("unchecked")
    public IETUIBaseHolder<ETPosUIData> resolveHolder(ETPosUIData data) {
        BlockEntity be = data.blockEntity();
        if (be instanceof IETUIHolder holder) {
            return holder;
        }
        if (be instanceof IETUIBaseHolder<?> holder) {
            return (IETUIBaseHolder<ETPosUIData>) holder;
        }
        return null;
    }

    public void open(ServerPlayer player, BlockPos pos) {
        open(player, pos, null, null);
    }

    public boolean open(Player player, BlockPos pos) {
        return open(player, pos, null, null);
    }

    public void open(ServerPlayer player, BlockPos pos, Direction side) {
        open(player, pos, side, null);
    }

    public boolean open(Player player, BlockPos pos, Direction side) {
        return open(player, pos, side, null);
    }

    public void open(ServerPlayer player, BlockPos pos, CompoundTag extra) {
        open(player, pos, null, extra);
    }

    public boolean open(Player player, BlockPos pos, CompoundTag extra) {
        return open(player, pos, null, extra);
    }

    public void open(ServerPlayer player, BlockPos pos, Direction side, CompoundTag extra) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(pos, "pos");
        open(player, new ETPosUIData(player, pos, side, extra));
    }

    public boolean open(Player player, BlockPos pos, Direction side, CompoundTag extra) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, pos, side, extra);
            return true;
        }
        return false;
    }

    public void open(ServerPlayer player, BlockEntity blockEntity) {
        open(player, blockEntity, null, null);
    }

    public boolean open(Player player, BlockEntity blockEntity) {
        return open(player, blockEntity, null, null);
    }

    public void open(ServerPlayer player, BlockEntity blockEntity, Direction side) {
        open(player, blockEntity, side, null);
    }

    public boolean open(Player player, BlockEntity blockEntity, Direction side) {
        return open(player, blockEntity, side, null);
    }

    public void open(ServerPlayer player, BlockEntity blockEntity, CompoundTag extra) {
        open(player, blockEntity, null, extra);
    }

    public boolean open(Player player, BlockEntity blockEntity, CompoundTag extra) {
        return open(player, blockEntity, null, extra);
    }

    public void open(ServerPlayer player, BlockEntity blockEntity, Direction side, CompoundTag extra) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(blockEntity, "blockEntity");
        if (blockEntity.isRemoved()) {
            throw new IllegalArgumentException("Cannot open UI for a removed BlockEntity");
        }
        if (blockEntity.getLevel() != player.level()) {
            throw new IllegalArgumentException("BlockEntity must be in the same level as the player");
        }
        open(player, blockEntity.getBlockPos(), side, extra);
    }

    public boolean open(Player player, BlockEntity blockEntity, Direction side, CompoundTag extra) {
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, blockEntity, side, extra);
            return true;
        }
        return false;
    }
}
