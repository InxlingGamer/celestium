package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.inklinggamer.celestium.world.CelestiumPlacedEarthState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
    // If another mod replaces moveBlocks, lose tracking instead of failing startup.
    @ModifyExpressionValue(method = "moveBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToPush()Ljava/util/List;"), require = 0)
    private List<BlockPos> celestium$movePlacedEarth(List<BlockPos> toPush,
                                                     @Local(argsOnly = true) Level level,
                                                     @Local(argsOnly = true) Direction direction,
                                                     @Local(argsOnly = true) boolean extending) {
        if (level instanceof ServerLevel serverLevel) {
            CelestiumPlacedEarthState.get(serverLevel).move(toPush, extending ? direction : direction.getOpposite());
        }
        return toPush;
    }
}
