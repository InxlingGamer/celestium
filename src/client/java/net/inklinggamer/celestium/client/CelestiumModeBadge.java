package net.inklinggamer.celestium.client;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The modes of the held Celestium Pickaxe or Shovel, right of the hotbar. */
public final class CelestiumModeBadge {
    private static final int HOTBAR_HALF_WIDTH = 91;
    private static final int HOTBAR_HEIGHT = 22;
    private static final int GAP = 6;
    private static final int OFFHAND_SLOT_WIDTH = 29;
    /** The game's attack indicator can stand right of the hotbar. */
    private static final int ATTACK_INDICATOR_WIDTH = 24;
    static final int ON_COLOR = 0xFF55FF55;
    static final int FORTUNE_COLOR = 0xFFFFC94A;
    static final int SILK_TOUCH_COLOR = 0xFF8FE3FF;
    /** Light enough to see on dark ground, darker than the On green. */
    private static final int GLYPH_OFF_COLOR = 0xFF9A9A9A;

    private CelestiumModeBadge() {
    }

    public static void render(GuiGraphicsExtractor graphics, Player player) {
        if (player == null || player.isSpectator() || !CelestiumClientOptions.isModeBadgeEnabled()) {
            return;
        }

        ItemStack held = player.getMainHandItem();
        boolean pickaxe = CelestiumGear.isActive(held, ModItems.CELESTIUM_PICKAXE);
        boolean showGrid = CelestiumSettings.client().areaMining();
        if (!pickaxe && (!showGrid || !CelestiumGear.isActive(held, ModItems.CELESTIUM_SHOVEL))) {
            return;
        }

        boolean silk = pickaxe && CelestiumPickaxeHelper.isSilkModeEnabled(held);
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        int x = graphics.guiWidth() / 2 + HOTBAR_HALF_WIDTH + GAP;
        if (!player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.LEFT) {
            x += OFFHAND_SLOT_WIDTH;
        }
        if (client.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
            x += ATTACK_INDICATOR_WIDTH;
        }
        int bottom = graphics.guiHeight();
        int hotbarTop = bottom - HOTBAR_HEIGHT;

        // A 3x3 grid that lights up (the user's pick), and the enchantment of the pickaxe below it.
        if (showGrid) {
            boolean area = pickaxe ? CelestiumPickaxeHelper.isAreaMiningEnabled(held) : CelestiumShovelHelper.isAreaMiningEnabled(held);
            int glyphY = pickaxe ? hotbarTop + 2 : hotbarTop + 6;
            drawGrid(graphics, x, glyphY, area ? ON_COLOR : GLYPH_OFF_COLOR);
        }
        if (pickaxe) {
            graphics.text(font, enchantment(silk), x, hotbarTop + (showGrid ? 13 : 2), silk ? SILK_TOUCH_COLOR : FORTUNE_COLOR, true);
        }
    }

    private static Component enchantment(boolean silk) {
        return Component.translatable(silk ? "hud.celestium.mode.silk_touch" : "hud.celestium.mode.fortune");
    }

    /** Nine squares of 2x2 pixels with a gap of 1, 8x8 in all. */
    private static void drawGrid(GuiGraphicsExtractor graphics, int x, int y, int color) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                int left = x + column * 3;
                int top = y + row * 3;
                graphics.fill(left + 1, top + 1, left + 3, top + 3, 0xFF000000);
                graphics.fill(left, top, left + 2, top + 2, color);
            }
        }
    }

}
