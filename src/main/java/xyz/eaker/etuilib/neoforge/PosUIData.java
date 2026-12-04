package xyz.eaker.etuilib.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

/**
 * Standard block-position locator payload shared by {@link BlockEntityUIFactory}
 * and custom position-based {@link ETUIFactory} implementations.
 */
public record PosUIData(Player player, BlockPos pos) {

    public PosUIData {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(pos, "pos");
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
