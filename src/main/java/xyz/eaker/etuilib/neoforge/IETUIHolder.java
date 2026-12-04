package xyz.eaker.etuilib.neoforge;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Convenience {@link IETUIBaseHolder} specialization for {@link BlockEntity} implementations.
 * Provides default non-removed + 8-block distance {@link #stillValid(Player, PosUIData)} checks.
 */
@FunctionalInterface
public interface IETUIHolder extends IETUIBaseHolder<PosUIData> {

    double DEFAULT_MAX_DISTANCE_SQ = 8.0 * 8.0;

    @Override
    default boolean stillValid(Player player, PosUIData data) {
        BlockEntity be = data.blockEntity();
        if (be == null || be.isRemoved() || be != this) {
            return false;
        }
        return data.squaredDistance(player) <= DEFAULT_MAX_DISTANCE_SQ;
    }
}
