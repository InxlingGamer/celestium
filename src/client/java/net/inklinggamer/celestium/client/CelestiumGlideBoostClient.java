package net.inklinggamer.celestium.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.inklinggamer.celestium.network.BoostCelestiumGlidePayload;
import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.minecraft.client.Minecraft;

/** Sends the glide boost when jump is pressed during a glide. The server decides whether it happens. */
public final class CelestiumGlideBoostClient {
    private static boolean wasJumpDown;
    private static boolean wasGliding;

    private CelestiumGlideBoostClient() {
    }

    public static void tick(Minecraft client) {
        if (client.player == null) {
            wasJumpDown = false;
            wasGliding = false;
            return;
        }

        boolean jumpDown = client.options.keyJump.isDown();
        boolean gliding = client.player.isFallFlying();
        // The press that starts a glide must not boost it too, so the glide has to be going already.
        if (jumpDown && !wasJumpDown && wasGliding
                && CelestiumLeggingsManager.canGlideBoost(client.player)
                && ClientPlayNetworking.canSend(BoostCelestiumGlidePayload.ID)) {
            ClientPlayNetworking.send(new BoostCelestiumGlidePayload());
        }

        wasJumpDown = jumpDown;
        wasGliding = gliding;
    }
}
