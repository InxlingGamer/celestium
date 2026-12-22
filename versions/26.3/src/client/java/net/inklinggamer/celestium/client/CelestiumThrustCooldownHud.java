package net.inklinggamer.celestium.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

public final class CelestiumThrustCooldownHud {
    private static final Identifier BACKGROUND_TEXTURE = Identifier.withDefaultNamespace("boss_bar/pink_background");
    private static final Identifier PROGRESS_TEXTURE = Identifier.withDefaultNamespace("boss_bar/pink_progress");
    private static final Identifier ICON_TEXTURE = Identifier.fromNamespaceAndPath("celestium", "hud/double_jump");
    private static final RenderPipeline RENDER_PIPELINE = RenderPipelines.GUI_TEXTURED;

    private static long cooldownStartedAtMs;
    private static long cooldownDurationMs;

    private CelestiumThrustCooldownHud() {
    }

    public static void syncCooldown(int remainingTicks) {
        if (remainingTicks <= 0) {
            clear();
            return;
        }

        cooldownStartedAtMs = Util.getMillis();
        cooldownDurationMs = remainingTicks * 50L;
    }

    public static void tick(Minecraft client) {
        if (client.player == null || client.level == null) {
            clear();
        }
    }

    public static boolean isActive() {
        if (cooldownDurationMs <= 0L) {
            return false;
        }

        if (Util.getMillis() >= cooldownStartedAtMs + cooldownDurationMs) {
            clear();
            return false;
        }

        return true;
    }

    public static void renderNearHotbar(GuiGraphicsExtractor drawContext, Player player) {
        if (!isActive() || player == null) {
            return;
        }

        // The row above the rage and stun bars.
        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(drawContext, player).rowAbove();
        drawContext.blitSprite(RENDER_PIPELINE, BACKGROUND_TEXTURE, layout.x(), layout.y(), layout.width(), LeftHotbarStatusBarLayout.BAR_HEIGHT);
        drawContext.blitSprite(RENDER_PIPELINE, ICON_TEXTURE, layout.iconX(), layout.iconY(), LeftHotbarStatusBarLayout.ICON_SIZE, LeftHotbarStatusBarLayout.ICON_SIZE);

        int progressWidth = Mth.clamp((int) (getProgress() * layout.width()), 0, layout.width());
        if (progressWidth > 0) {
            drawContext.blitSprite(RENDER_PIPELINE, PROGRESS_TEXTURE, layout.x(), layout.y(), progressWidth, LeftHotbarStatusBarLayout.BAR_HEIGHT);
        }
    }

    private static float getProgress() {
        if (cooldownDurationMs <= 0L) {
            return 1.0F;
        }

        long elapsedMs = Util.getMillis() - cooldownStartedAtMs;
        return Mth.clamp((float) elapsedMs / (float) cooldownDurationMs, 0.0F, 1.0F);
    }

    private static void clear() {
        cooldownStartedAtMs = 0L;
        cooldownDurationMs = 0L;
    }
}
