package xyz.eaker.etlib.api.ui;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

/**
 * Standard block-position locator payload shared by {@link ETBlockEntityUIFactory}
 * and custom position-based {@link ETUIFactory} implementations.
 *
 * <p>Supports an optional clicked face {@link #side()} (e.g. for sided pipes/machines that open
 * different UIs per face) and an optional {@link #extra()} {@link CompoundTag} for arbitrary
 * additional open parameters.
 */
public record ETPosUIData(Player player, BlockPos pos, Direction side, CompoundTag extra) {

    public ETPosUIData {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(pos, "pos");
        extra = extra != null ? extra : new CompoundTag();
    }

    public ETPosUIData(Player player, BlockPos pos) {
        this(player, pos, null, new CompoundTag());
    }

    public ETPosUIData(Player player, BlockPos pos, Direction side) {
        this(player, pos, side, new CompoundTag());
    }

    public ETPosUIData(Player player, BlockPos pos, CompoundTag extra) {
        this(player, pos, null, extra);
    }

    public boolean hasSide() {
        return side != null;
    }

    public boolean hasExtra() {
        return !extra.isEmpty();
    }

    public Level level() {
        return player.level();
    }

    public BlockEntity blockEntity() {
        return level().getBlockEntity(pos);
    }

    public double squaredDistance(Player other) {
        return other.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }
}
