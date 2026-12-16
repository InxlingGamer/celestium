package net.inklinggamer.celestium.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * Keeps the held item's name above the armor bar when the chestplate adds a second row of hearts.
 * Fabric raises the name and the overlay message over tall status bars, but only once a mod registers a bar,
 * so this registers an empty one.
 */
public final class ItemNamePosition {
    private static final Identifier EMPTY_BAR = Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "item_name_position");
    private static final int STATUS_BARS_BOTTOM = 39;

    private ItemNamePosition() {
    }

    public static void initialize() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.ARMOR_BAR, EMPTY_BAR, (graphics, deltaTracker) -> {
        });
        HudStatusBarHeightRegistry.addLeft(EMPTY_BAR, ItemNamePosition::barHeight);
    }

    private static int barHeight(Player player) {
        // Creative and Spectator show no hearts or armor, but Fabric still counts them. Cancel them out.
        Minecraft client = Minecraft.getInstance();
        return client.gameMode != null && client.gameMode.canHurtPlayer()
                ? 0
                : STATUS_BARS_BOTTOM - HudStatusBarHeightRegistry.getHeight(EMPTY_BAR);
    }
}
