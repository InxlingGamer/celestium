package net.inklinggamer.celestium.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

public final class CelestiumSlamCooldownHud {
    private static final Identifier BACKGROUND_TEXTURE = Identifier.withDefaultNamespace("boss_bar/yellow_background");
    private static final Identifier PROGRESS_TEXTURE = Identifier.withDefaultNamespace("boss_bar/yellow_progress");
    private static final Identifier ICON_TEXTURE = Identifier.fromNamespaceAndPath("celestium", "hud/slam");
    private static final RenderPipeline RENDER_PIPELINE = RenderPipelines.GUI_TEXTURED;

    /**
     * Ticks left, counted down by the client while the game runs. Not the game time of the world: when joining, the
     * cooldown arrives before the server has sent that time. A refused slam sends the server's value again.
     */
    private static int remaining;
    private static int durationTicks;

    private CelestiumSlamCooldownHud() {
    }

    public static void syncCooldown(int remainingTicks) {
        if (remainingTicks <= 0) {
            reset();
            return;
        }

        remaining = remainingTicks;
        durationTicks = remainingTicks;
    }

    public static void tick(Minecraft client) {
        if (client.level != null && !client.isPaused() && remaining > 0) {
            remaining--;
        }
    }

    /** Called when the connection ends: the next server sends its own value. */
    public static void reset() {
        remaining = 0;
        durationTicks = 0;
    }

    public static int remainingTicks() {
        return remaining;
    }

    public static boolean isActive() {
        return remainingTicks() > 0;
    }

    public static void renderNearHotbar(GuiGraphicsExtractor drawContext, Player player) {
        if (!isVisible(player)) {
            return;
        }

        LeftHotbarStatusBarLayout.Layout layout = LeftHotbarStatusBarLayout.resolve(drawContext, player);
        drawContext.blitSprite(RENDER_PIPELINE, BACKGROUND_TEXTURE, layout.x(), layout.y(), layout.width(), LeftHotbarStatusBarLayout.BAR_HEIGHT);

        drawContext.blitSprite(RENDER_PIPELINE, ICON_TEXTURE, layout.iconX(), layout.centeredIconY(), LeftHotbarStatusBarLayout.ICON_SIZE, LeftHotbarStatusBarLayout.ICON_SIZE);

        int progressWidth = Mth.clamp((int) (getProgress() * layout.width()), 0, layout.width());
        if (progressWidth > 0) {
            drawContext.blitSprite(RENDER_PIPELINE, PROGRESS_TEXTURE, layout.x(), layout.y(), progressWidth, LeftHotbarStatusBarLayout.BAR_HEIGHT);
        }
    }

    private static boolean isVisible(Player player) {
        return player != null
                && isActive()
                && CelestiumGear.isActive(player.getMainHandItem(), ModItems.CELESTIUM_SHOVEL);
    }

    private static float getProgress() {
        return durationTicks <= 0 ? 1.0F : (float) (durationTicks - remaining) / durationTicks;
    }

}
