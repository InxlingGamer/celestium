package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityMixin {
    // If another mod replaces these methods, lose tracking instead of failing startup.
    @Inject(method = "fall", at = @At("RETURN"), require = 0)
    private static void celestium$startFalling(Level level, BlockPos pos, BlockState state,
                                               CallbackInfoReturnable<FallingBlockEntity> cir) {
        if (level instanceof ServerLevel serverLevel) {
            CelestiumShovelManager.onBlockStartsFalling(serverLevel, pos, cir.getReturnValue());
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Fallable;onLand(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/item/FallingBlockEntity;)V"), require = 0)
    private void celestium$land(Fallable block, Level level, BlockPos pos, BlockState landedState,
                                BlockState replacedState, FallingBlockEntity entity, Operation<Void> original) {
        original.call(block, level, pos, landedState, replacedState, entity);
        if (level instanceof ServerLevel serverLevel) {
            CelestiumShovelManager.onFallingBlockLands(serverLevel, pos, landedState, entity);
        }
    }
}
