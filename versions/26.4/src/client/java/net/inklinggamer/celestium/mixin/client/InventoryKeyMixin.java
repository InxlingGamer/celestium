package net.inklinggamer.celestium.mixin.client;

import net.inklinggamer.celestium.client.CelestiumPickaxeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Since 26.4 this method also gets the keys that somebody types in the search box of the recipe book. */
@Mixin(AbstractContainerScreen.class)
public abstract class InventoryKeyMixin {
    @Inject(method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true)
    private void celestium$switchPickaxeMode(KeyEvent event, CallbackInfoReturnable<Boolean> info) {
        if ((Object) this instanceof InventoryScreen screen && !screen.isInputCaptured() && CelestiumPickaxeClient.handleInventoryKeyPress(Minecraft.getInstance(), screen, event)) {
            info.setReturnValue(true);
        }
    }
}
