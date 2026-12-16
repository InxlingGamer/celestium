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
 * so this registers an empty one. It has to be below the armor bar, because since Minecraft 26.3 Fabric makes
 * room for the text by counting the topmost bar twice.
 */
public final class ItemNamePosition {
    private static final Identifier EMPTY_BAR = Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "item_name_position");

    private ItemNamePosition() {
    }

    public static void initialize() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.ARMOR_BAR, EMPTY_BAR, (graphics, deltaTracker) -> {
        });
        HudStatusBarHeightRegistry.addLeft(EMPTY_BAR, ItemNamePosition::barHeight);
    }

    private static int barHeight(Player player) {
        // Creative and Spectator show no hearts or armor, but Fabric still counts them. Cancel them out.
        Minecraft client = Minecraft.getInstance();
        return client.gameMode != null && client.gameMode.canHurtPlayer()
                ? 0
                : -HudStatusBarHeightRegistry.getElementHeight(VanillaHudElements.HEALTH_BAR)
                        - HudStatusBarHeightRegistry.getElementHeight(VanillaHudElements.ARMOR_BAR);
    }
}
