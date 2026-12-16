package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.item.CelestiumNameStyle;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackNameMixin {
    @Inject(method = "getHoverName()Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true)
    private void celestium$styleName(CallbackInfoReturnable<Component> cir) {
        ItemStack stack = (ItemStack) (Object) this;
        if (!stack.isEmpty()) {
            cir.setReturnValue(CelestiumNameStyle.style(BuiltInRegistries.ITEM.getKey(stack.getItem()),
                    cir.getReturnValue(), stack.has(DataComponents.CUSTOM_NAME)));
        }
    }
}
