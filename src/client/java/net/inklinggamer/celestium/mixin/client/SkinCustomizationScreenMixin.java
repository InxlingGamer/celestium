package net.inklinggamer.celestium.mixin.client;

import java.util.List;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the switch for the armor glow to Options, Skin Customization. */
@Mixin(SkinCustomizationScreen.class)
public abstract class SkinCustomizationScreenMixin extends OptionsSubScreen {
    private SkinCustomizationScreenMixin(Screen lastScreen, Options options, Component title) {
        super(lastScreen, options, title);
    }

    @Inject(method = "addOptions", at = @At("TAIL"))
    private void celestium$addArmorGlow(CallbackInfo ci) {
        this.list.addSmall(List.of(CycleButton.onOffBuilder(CelestiumClientOptions.isArmorGlowEnabled())
                .withTooltip(value -> Tooltip.create(Component.translatable("options.celestium.armor_glow.tooltip")))
                .create(Component.translatable("options.celestium.armor_glow"), (button, value) -> CelestiumClientOptions.setArmorGlow(value))));
    }
}
