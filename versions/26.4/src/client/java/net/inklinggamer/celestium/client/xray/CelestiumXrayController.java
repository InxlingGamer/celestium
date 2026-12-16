package net.inklinggamer.celestium.client.xray;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.network.ToggleCelestiumPickaxeAreaModePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import com.mojang.blaze3d.platform.InputConstants;

public final class CelestiumXrayController {
    private static final KeyMapping TOGGLE_KEY = new KeyMapping(
            "key.celestium.celestium_xray", InputConstants.KEY_X, KeyMapping.Category.GAMEPLAY);
    private static final VisionOreCache CACHE = new VisionOreCache();
    private static ClientLevel currentWorld;
    private static VisionOreCache.Source source;
    private static boolean helmetEquipped;
    private static boolean xrayEnabledByPlayer;
    private CelestiumXrayController() {}

    public static void initialize() {
        KeyMappingHelper.registerKeyMapping(TOGGLE_KEY);
        CelestiumXrayIrisCompat.register();
    }
    public static void tick(Minecraft client) {
        if (client.player == null || client.level == null) { clearState(); return; }
        if (currentWorld != client.level) {
            clearState();
            currentWorld = client.level;
            source = VisionOreCache.source(currentWorld);
        }
        // Seeing through blocks is only allowed where the server itself runs Celestium and announced its channels.
        boolean equipped = ClientPlayNetworking.canSend(ToggleCelestiumPickaxeAreaModePayload.ID)
                && client.player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CELESTIUM_HELMET);
        if (!equipped && helmetEquipped) { CACHE.clear(); xrayEnabledByPlayer = false; }
        helmetEquipped = equipped;
        while (TOGGLE_KEY.consumeClick()) {
            if (!helmetEquipped) {
                xrayEnabledByPlayer = false;
                client.player.sendOverlayMessage(Component.translatable("message.celestium.celestium_xray_requires_helmet"));
            } else {
                xrayEnabledByPlayer = !xrayEnabledByPlayer;
                client.player.sendOverlayMessage(Component.translatable(xrayEnabledByPlayer
                        ? "message.celestium.celestium_xray_enabled" : "message.celestium.celestium_xray_disabled"));
            }
        }
        // Revision reconciliation runs every tick (27 small checks), stronger than the old 20-tick refresh.
        // Enabled Vision finishes all necessary work now, so its first frame never waits for a scan budget.
        if (helmetEquipped) CACHE.refresh(source, client.player.blockPosition(), isActive());
    }
    public static void render(LevelSubmitContext context) {
        if (!isActive() || currentWorld != Minecraft.getInstance().level || CelestiumXrayIrisCompat.isShadowPass()) return;
        CelestiumXrayRenderer.render(context, CACHE.batches());
    }
    private static boolean isActive() { return helmetEquipped && xrayEnabledByPlayer; }
    private static void clearState() {
        helmetEquipped = false;
        xrayEnabledByPlayer = false;
        currentWorld = null;
        source = null;
        CACHE.clear();
    }
}
