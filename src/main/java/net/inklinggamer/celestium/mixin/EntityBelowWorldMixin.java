package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.item.CelestiumDrops;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityBelowWorldMixin {
    @Inject(method = "onBelowWorld", at = @At("HEAD"), cancellable = true)
    private void celestium$rescueDrop(CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity drop && !drop.level().isClientSide() && CelestiumDrops.isCelestiumItem(drop.getItem())) {
            // Leave the last block of the climb to the item tick.
            drop.setPos(drop.getX(), drop.level().getMinY() - 1, drop.getZ());
            ci.cancel();
        }
    }
}
