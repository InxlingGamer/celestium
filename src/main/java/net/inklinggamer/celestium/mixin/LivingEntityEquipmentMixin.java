package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * [1.3] Break protection. Minecraft gives no attribute modifiers (armor, toughness, knockback resistance, attack damage
 * and speed, Efficiency) for an item that is broken. A dormant Celestium item counts as broken here. When it goes
 * dormant or is repaired, its durability changes, so the game sees a new item in the slot and runs this again.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityEquipmentMixin {
    @WrapOperation(method = "collectEquipmentChanges", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isBroken()Z"))
    private boolean celestium$dormantCountsAsBroken(ItemStack stack, Operation<Boolean> original) {
        return original.call(stack) || CelestiumGear.isDormant(stack);
    }
}
