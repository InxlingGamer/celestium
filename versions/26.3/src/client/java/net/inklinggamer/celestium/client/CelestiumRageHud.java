package net.inklinggamer.celestium.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

public final class CelestiumRageHud {
    private static final int MAX_RAGE_STACKS = 10;
    private static final Identifier BACKGROUND_TEXTURE = Identifier.withDefaultNamespace("boss_bar/red_background");
    private static final Identifier PROGRESS_TEXTURE = Identifier.withDefaultNamespace("boss_bar/red_progress");
    private static final Identifier ICON_TEXTURE = Identifier.fromNamespaceAndPath("celestium", "hud/rage");
    private static final RenderPipeline RENDER_PIPELINE = RenderPipelines.GUI_TEXTURED;
    private static final int NUMBER_COLOR = 0xFFFFD9D9;
    private static final int NUMBER_OUTLINE_COLOR = 0xFF2B0000;
    private static final long MAX_STACK_PULSE_PERIOD_MS = 1050L;
    private static final int MAX_STACK_DARK_RED_RGB = 0x6E0000;
    private static final int MAX_STACK_LIGHT_RED_RGB = 0xFF8A8A;

    private static int rageStacks;

    private CelestiumRageHud() {
    }

    public static void syncStacks(int stacks) {
        rageStacks = Mth.clamp(stacks, 0, MAX_RAGE_STACKS);
    }

    public static void tick(Minecraft client) {
        if (client.player == null || client.level == null) {
            rageStacks = 0;
        }
    }

    public static void renderNearHotbar(GuiGraphicsExtractor drawContext, Player player) {
        if (!isVisible(player)) {
            return;
        }

        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(drawContext, player);
        int barX = layout.x();
        int barY = layout.y();
        int barWidth = layout.width();

        drawContext.blitSprite(RENDER_PIPELINE, BACKGROUND_TEXTURE, barX, barY, barWidth, LeftHotbarStatusBarLayout.BAR_HEIGHT);

        drawContext.blitSprite(RENDER_PIPELINE, ICON_TEXTURE, layout.iconX(), layout.iconY(), LeftHotbarStatusBarLayout.ICON_SIZE, LeftHotbarStatusBarLayout.ICON_SIZE);

        int progressWidth = Mth.clamp((int) ((rageStacks / (float) MAX_RAGE_STACKS) * barWidth), 0, barWidth);
        if (progressWidth <= 0) {
            return;
        }

        drawContext.blitSprite(RENDER_PIPELINE, PROGRESS_TEXTURE, barX, barY, progressWidth, LeftHotbarStatusBarLayout.BAR_HEIGHT);
        if (rageStacks == MAX_RAGE_STACKS) {
            renderMaxStackPulse(drawContext, barX, barY, progressWidth);
        }
        renderStackNumber(drawContext, barX + barWidth / 2, barY - 1);
    }

    /** With a dark outline, like the game's experience level. */
    private static void renderStackNumber(GuiGraphicsExtractor drawContext, int centerX, int y) {
        Font font = Minecraft.getInstance().font;
        String number = Integer.toString(rageStacks);
        int x = centerX - font.width(number) / 2;
        drawContext.text(font, number, x + 1, y, NUMBER_OUTLINE_COLOR, false);
        drawContext.text(font, number, x - 1, y, NUMBER_OUTLINE_COLOR, false);
        drawContext.text(font, number, x, y + 1, NUMBER_OUTLINE_COLOR, false);
        drawContext.text(font, number, x, y - 1, NUMBER_OUTLINE_COLOR, false);
        drawContext.text(font, number, x, y, NUMBER_COLOR, false);
    }

    private static boolean isVisible(Player player) {
        return player != null
                && rageStacks > 0
                && (CelestiumGear.isActive(player.getMainHandItem(), ModItems.CELESTIUM_SWORD)
                || CelestiumGear.isActive(player.getMainHandItem(), ModItems.CELESTIUM_AXE));
    }

    private static void renderMaxStackPulse(GuiGraphicsExtractor drawContext, int x, int y, int progressWidth) {
        float cycle = (Util.getMillis() % MAX_STACK_PULSE_PERIOD_MS) / (float) MAX_STACK_PULSE_PERIOD_MS;
        float breathe = 0.5F + 0.5F * Mth.sin(cycle * (float) (Math.PI * 2.0D));
        int darkAlpha = Mth.clamp((int) Mth.lerp(breathe, 48.0F, 92.0F), 0, 255);
        drawContext.fill(x, y, x + progressWidth, y + LeftHotbarStatusBarLayout.BAR_HEIGHT, withAlpha(MAX_STACK_DARK_RED_RGB, darkAlpha));

        float bandWidth = Math.max(10.0F, progressWidth * 0.28F);
        float bandCenter = Mth.lerp(cycle, -bandWidth, progressWidth + bandWidth);
        float highlightStrength = 0.65F + 0.35F * breathe;

        for (int column = 0; column < progressWidth; column++) {
            float distance = Math.abs((column + 0.5F) - bandCenter);
            float normalized = 1.0F - distance / bandWidth;
            if (normalized <= 0.0F) {
                continue;
            }

            float intensity = normalized * normalized * highlightStrength;
            int lightAlpha = Mth.clamp((int) (intensity * 170.0F), 0, 255);
            if (lightAlpha > 0) {
                drawContext.fill(x + column, y, x + column + 1, y + LeftHotbarStatusBarLayout.BAR_HEIGHT, withAlpha(MAX_STACK_LIGHT_RED_RGB, lightAlpha));
            }
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return (alpha << 24) | rgb;
    }
}
