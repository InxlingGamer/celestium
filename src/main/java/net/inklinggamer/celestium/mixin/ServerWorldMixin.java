package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumHoeHelper;
import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerLevel.class)
public abstract class ServerWorldMixin {
    @Redirect(
            method = "tickChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"
            )
    )
    private void celestium$boostCelestiumHoeCropGrowth(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        boolean shouldBoost = CelestiumHoeManager.shouldApplyGrowthBoost(world, pos, state);
        state.randomTick(world, pos, random);

        if (!shouldBoost) {
            return;
        }

        // The holders cannot move during this loop, so only the crop itself is checked again (it may be ripe now).
        int grown = 0;
        for (int tick = 1; tick < CelestiumSettings.server().growthAuraSpeed(); tick++) {
            BlockState currentState = world.getBlockState(pos);
            if (!CelestiumHoeHelper.isGrowthBoostedCrop(currentState)) {
                break;
            }

            currentState.randomTick(world, pos, random);
            if (world.getBlockState(pos) != currentState) {
                grown++;
            }
        }
        // Each growth step that the extra ticks made counts for the statistic of the nearest holder.
        if (grown > 0) {
            CelestiumHoeManager.creditGrowth(world, pos, grown);
        }
    }
}
