package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * [1.3] Break protection. The enchantments of a dormant Celestium item do nothing in combat or as protection (Protection,
 * Feather Falling, Thorns, Sharpness, Fire Aspect, Knockback, Breach, Density and so on). Otherwise a dormant item would
 * protect or hurt for ever without losing durability. Mending and Unbreaking use other methods and keep working, so
 * Mending can still repair it.
 */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    /** Worn and held items: protection, immunity, Thorns, ticking and location effects (Frost Walker, Soul Speed). */
    @WrapOperation(method = "runIterationOnEquipment", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack celestium$skipDormantEquipment(LivingEntity owner, EquipmentSlot slot, Operation<ItemStack> original) {
        ItemStack stack = original.call(owner, slot);
        return CelestiumGear.isDormant(stack) ? ItemStack.EMPTY : stack;
    }

    /** The attacker's weapon after a hit (Fire Aspect and others). The victim's armor is handled above. */
    @ModifyVariable(method = "doPostAttackEffectsWithItemSourceOnBreak", at = @At("HEAD"), argsOnly = true)
    private static @Nullable ItemStack celestium$skipDormantWeapon(@Nullable ItemStack source) {
        return source != null && CelestiumGear.isDormant(source) ? null : source;
    }

    @WrapOperation(method = "doPostPiercingAttackEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getWeaponItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack celestium$skipDormantPiercingWeapon(LivingEntity user, Operation<ItemStack> original) {
        ItemStack stack = original.call(user);
        return CelestiumGear.isDormant(stack) ? ItemStack.EMPTY : stack;
    }

    @Inject(method = "modifyDamage", at = @At("HEAD"), cancellable = true)
    private static void celestium$dormantDamage(ServerLevel level, ItemStack stack, Entity victim, DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if (CelestiumGear.isDormant(stack)) {
            cir.setReturnValue(damage);
        }
    }

    @Inject(method = "modifyFallBasedDamage", at = @At("HEAD"), cancellable = true)
    private static void celestium$dormantFallBasedDamage(ServerLevel level, ItemStack stack, Entity victim, DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if (CelestiumGear.isDormant(stack)) {
            cir.setReturnValue(damage);
        }
    }

    @Inject(method = "modifyArmorEffectiveness", at = @At("HEAD"), cancellable = true)
    private static void celestium$dormantArmorEffectiveness(ServerLevel level, ItemStack stack, Entity victim, DamageSource source, float armorFraction, CallbackInfoReturnable<Float> cir) {
        if (CelestiumGear.isDormant(stack)) {
            cir.setReturnValue(armorFraction);
        }
    }

    @Inject(method = "modifyKnockback", at = @At("HEAD"), cancellable = true)
    private static void celestium$dormantKnockback(ServerLevel level, ItemStack stack, Entity victim, DamageSource source, float knockback, CallbackInfoReturnable<Float> cir) {
        if (CelestiumGear.isDormant(stack)) {
            cir.setReturnValue(knockback);
        }
    }
}
