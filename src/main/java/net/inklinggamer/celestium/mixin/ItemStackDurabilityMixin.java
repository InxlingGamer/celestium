package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.util.SwitchSound;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** [1.3] Break protection: Celestium gear stops at its last durability point and is dormant there (see {@link CelestiumGear}). */
@Mixin(ItemStack.class)
public abstract class ItemStackDurabilityMixin {
    /**
     * Every loss of durability ends here ({@code hurtAndBreak}, {@code hurtWithoutBreaking}), after Unbreaking and after the
     * Creative check. Instead of reaching the maximum, which would destroy the item, it stops one point short. The game
     * then goes on as usual with that value (advancement trigger, saving the damage) and finds nothing broken.
     */
    @ModifyVariable(method = "applyDamage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int celestium$keepLastPoint(int newDamage, @Local(argsOnly = true) @Nullable ServerPlayer player) {
        ItemStack self = (ItemStack) (Object) this;
        if (!CelestiumGear.isProtected(self)) {
            return newDamage;
        }

        int lastPoint = self.getMaxDamage() - 1;
        if (newDamage < lastPoint) {
            return newDamage;
        }

        if (self.getDamageValue() < lastPoint && player != null) {
            SwitchSound.playDormant(player);
        }
        return lastPoint;
    }

    /** A dormant tool mines like an empty hand. Otherwise it would mine for ever without losing durability. */
    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void celestium$dormantDestroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (CelestiumGear.isDormant((ItemStack) (Object) this)) {
            cir.setReturnValue(1.0F);
        }
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void celestium$dormantCorrectTool(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (CelestiumGear.isDormant((ItemStack) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    /**
     * A dormant item has no enchantment shimmer, on the icon and on worn armor (user, 2026-12-18). Asked every time the
     * item is drawn, so the shimmer is back as soon as the item is repaired.
     */
    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void celestium$dormantHasNoShimmer(CallbackInfoReturnable<Boolean> cir) {
        if (CelestiumGear.isDormant((ItemStack) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    /** A dormant tool does not till, strip, make paths or harvest. */
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void celestium$dormantUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (CelestiumGear.isDormant((ItemStack) (Object) this)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    /** A dormant spear cannot charge. Armor (it can be equipped) keeps its right-click, so it can still be put on and taken off. */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void celestium$dormantUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (CelestiumGear.isDormant(self) && !self.has(DataComponents.EQUIPPABLE)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
