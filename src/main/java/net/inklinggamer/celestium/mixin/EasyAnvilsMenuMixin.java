package net.inklinggamer.celestium.mixin;

import java.util.Objects;
import net.inklinggamer.celestium.item.CelestiumNameStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "fuzs.easyanvils.common.world.inventory.ModAnvilMenu", remap = false)
public abstract class EasyAnvilsMenuMixin {
    @ModifyVariable(method = "setItemName(Ljava/lang/String;)Z", at = @At("HEAD"), argsOnly = true, ordinal = 0,
            require = 1, expect = 1)
    private String celestium$plainServerName(String value) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        return CelestiumNameStyle.appliesTo(menu.getSlot(0).getItem()) ? CelestiumNameStyle.plainName(value) : value;
    }

    @Redirect(method = "createAnvilResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Objects;equals(Ljava/lang/Object;Ljava/lang/Object;)Z"),
            require = 1, expect = 1)
    private boolean celestium$compareNameText(Object submitted, Object displayed, ItemStack input, ItemStack addition, String name) {
        if (CelestiumNameStyle.appliesTo(input) && submitted != null && displayed != null) {
            return CelestiumNameStyle.plainName(celestium$text(submitted)).equals(CelestiumNameStyle.plainName(celestium$text(displayed)));
        }
        return Objects.equals(submitted, displayed);
    }

    /** Easy Anvils compares components on 26.2, and strings with formatting codes on the other versions. */
    @Unique
    private static String celestium$text(Object name) {
        return name instanceof Component component ? component.getString() : name.toString();
    }
}
