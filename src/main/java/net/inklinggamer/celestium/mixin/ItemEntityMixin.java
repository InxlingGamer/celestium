package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumDrops;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Shadow private int age;

    @Inject(method = "tick", at = @At("HEAD"))
    private void celestium$protectDrop(CallbackInfo ci) {
        ItemEntity drop = (ItemEntity) (Object) this;
        if (drop.level().isClientSide() || !CelestiumDrops.isCelestiumItem(drop.getItem())) {
            return;
        }

        // Reset only normal ages so items can still merge and the setting can be turned off.
        if (age > 0 && CelestiumSettings.server().dropsNeverDespawn()) {
            age = 0;
        }

        if (drop.getY() < drop.level().getMinY()) {
            drop.setNoGravity(true);
            drop.setDeltaMovement(0.0D, 0.25D, 0.0D);
            drop.setGlowingTag(true);
        } else if (drop.isNoGravity() && drop.hasGlowingTag() && drop.getDeltaMovement().y > 0.0D) {
            // Keep the saved flags so the rescued item stays visible and hovers after a restart.
            drop.setDeltaMovement(Vec3.ZERO);
        }
    }

    @Inject(method = "ignoreExplosion", at = @At("HEAD"), cancellable = true)
    private void celestium$ignoreExplosion(Explosion explosion, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity drop = (ItemEntity) (Object) this;
        if (!drop.level().isClientSide() && CelestiumDrops.isCelestiumItem(drop.getItem())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void celestium$preventDropDamage(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity drop = (ItemEntity) (Object) this;
        if ((source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.CACTUS)) && CelestiumDrops.isCelestiumItem(drop.getItem())) {
            cir.setReturnValue(false);
        }
    }
}
