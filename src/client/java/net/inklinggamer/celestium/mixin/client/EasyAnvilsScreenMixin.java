package net.inklinggamer.celestium.mixin.client;

import net.inklinggamer.celestium.item.CelestiumNameStyle;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Easy Anvils serializes component styles into its edit box; keep our colors out of editable text. */
@Pseudo
@Mixin(targets = "fuzs.easyanvils.common.client.gui.screens.inventory.ModAnvilScreen", remap = false)
public abstract class EasyAnvilsScreenMixin {
    @ModifyArg(method = "slotChanged(Lnet/minecraft/world/inventory/AbstractContainerMenu;ILnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/EditBox;setValue(Ljava/lang/String;)V"),
            index = 0, require = 1, expect = 1)
    private String celestium$plainEditableName(String value) {
        AnvilScreen screen = (AnvilScreen) (Object) this;
        return CelestiumNameStyle.appliesTo(screen.getMenu().getSlot(0).getItem())
                ? CelestiumNameStyle.plainName(value) : value;
    }

    @ModifyVariable(method = "onNameChanged(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0,
            require = 1, expect = 1)
    private String celestium$plainSubmittedName(String value) {
        AnvilScreen screen = (AnvilScreen) (Object) this;
        return CelestiumNameStyle.appliesTo(screen.getMenu().getSlot(0).getItem())
                ? CelestiumNameStyle.plainName(value) : value;
    }
}
