package net.inklinggamer.celestium;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.CelestiumBootsClient;
import net.inklinggamer.celestium.client.CelestiumClientNetworking;
import net.inklinggamer.celestium.client.CelestiumFroglightIrisCompat;
import net.inklinggamer.celestium.client.CelestiumHoeClient;
import net.inklinggamer.celestium.client.CelestiumGlideBoostClient;
import net.inklinggamer.celestium.client.CelestiumLeggingsClient;
import net.inklinggamer.celestium.client.CelestiumModeBadge;
import net.inklinggamer.celestium.client.CelestiumOreCounter;
import net.inklinggamer.celestium.client.CelestiumVeinSizeLabel;
import net.inklinggamer.celestium.client.CelestiumPickaxeClient;
import net.inklinggamer.celestium.client.CelestiumRageHud;
import net.inklinggamer.celestium.client.CelestiumSetGlowLayer;
import net.inklinggamer.celestium.client.CelestiumShovelClient;
import net.inklinggamer.celestium.client.CelestiumSlamCooldownHud;
import net.inklinggamer.celestium.client.CelestiumSpearStunCooldownHud;
import net.inklinggamer.celestium.client.CelestiumThrustCooldownHud;
import net.inklinggamer.celestium.client.CelestiumTooltips;
import net.inklinggamer.celestium.client.CelestiumTrialChamberLabel;
import net.inklinggamer.celestium.client.ItemNamePosition;
import net.inklinggamer.celestium.client.xray.CelestiumOreFilterKey;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.minecraft.resources.Identifier;

public class CelestiumClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            CelestiumFroglightIrisCompat.register();
        }

        CelestiumBootsClient.initialize();
        CelestiumLeggingsClient.initialize();
        CelestiumPickaxeClient.initialize();
        CelestiumShovelClient.initialize();
        CelestiumTooltips.initialize();
        CelestiumClientNetworking.registerReceivers();
        CelestiumXrayController.initialize();
        CelestiumOrePalette.initialize();
        CelestiumOreFilterKey.initialize();
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumRageHud::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumSlamCooldownHud::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumSpearStunCooldownHud::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumThrustCooldownHud::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumGlideBoostClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumHoeClient::tick);
        CelestiumSetGlowLayer.register();
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumPickaxeClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(CelestiumXrayController::tick);
        ItemNamePosition.initialize();
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "combat_status_bars"),
                (graphics, deltaTracker) -> {
                    if (net.minecraft.client.Minecraft.getInstance().player == null) {
                        return;
                    }

                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (CelestiumThrustCooldownHud.isActive()) {
                        CelestiumThrustCooldownHud.renderNearHotbar(graphics, player);
                    }
                    if (CelestiumSlamCooldownHud.isActive()) {
                        CelestiumSlamCooldownHud.renderNearHotbar(graphics, player);
                    }
                    if (CelestiumSpearStunCooldownHud.isActive()) {
                        CelestiumSpearStunCooldownHud.renderNearHotbar(graphics, player);
                    }
                    CelestiumRageHud.renderNearHotbar(graphics, player);
                    CelestiumTrialChamberLabel.render(graphics);
                }
        );
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "mode_badge"),
                (graphics, deltaTracker) -> CelestiumModeBadge.render(graphics, net.minecraft.client.Minecraft.getInstance().player));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "vein_size"),
                (graphics, deltaTracker) -> CelestiumVeinSizeLabel.render(graphics));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "ore_counter"),
                (graphics, deltaTracker) -> CelestiumOreCounter.render(graphics));
        LevelRenderEvents.COLLECT_SUBMITS.register(CelestiumHoeClient::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(CelestiumPickaxeClient::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(CelestiumShovelClient::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(CelestiumXrayController::render);
    }
}
