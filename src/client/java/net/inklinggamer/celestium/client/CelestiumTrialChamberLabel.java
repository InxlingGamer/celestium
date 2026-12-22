package net.inklinggamer.celestium.client;

import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Shows the name and distance for every Ground Slam target on the HUD so shader packs leave them unchanged. */
public final class CelestiumTrialChamberLabel {
    /** The beam of a far target is drawn closer, at this part of the render distance, because the game hides everything beyond it. */
    private static final double FAR_BEAM_RENDER_DISTANCE = 0.75D;
    /** From this distance on the beam grows with the distance, so it never looks thinner. */
    private static final double FULL_SIZE_DISTANCE = 32.0D;
    /** How far above the horizon the label is, as a part of the distance. */
    private static final double LABEL_HEIGHT = 0.1D;
    private static final double HIDDEN_WITHIN = 3.0D;
    private static final int BACKGROUND_COLOR = 0x90000000;

    private static Identifier target;
    private static BlockPos marker;
    private static Vec3 camera = Vec3.ZERO;
    private static boolean inFront;
    /** Where the label stands, worked out once per frame when the beam is drawn. */
    private static Vec3 label = Vec3.ZERO;

    private CelestiumTrialChamberLabel() {
    }

    /** Called when the beam is drawn. */
    static void update(BlockPos pos, CameraRenderState state, Identifier slamTarget) {
        target = slamTarget;
        marker = pos;
        camera = state.pos;
        if (pos != null) {
            label = labelPosition();
            Vector3f offset = label.subtract(camera).toVector3f();
            inFront = state.viewRotationMatrix.transformPosition(offset).z < 0.0F;
        }
    }

    public static void render(GuiGraphicsExtractor graphics) {
        if (marker == null || !inFront || distance(marker, camera) < HIDDEN_WITHIN) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        Vec3 point = client.gameRenderer.projectPointToScreen(label);
        Component text = Component.translatable("hud.celestium.slam_target_distance",
                CelestiumSlamTarget.displayName(target), Math.round(distance(marker, client.player.position())));
        int halfWidth = client.font.width(text) / 2;
        int x = (int) Math.round((point.x * 0.5D + 0.5D) * graphics.guiWidth());
        int y = (int) Math.round((0.5D - point.y * 0.5D) * graphics.guiHeight());
        if (x + halfWidth < 0 || x - halfWidth > graphics.guiWidth()) {
            return;
        }

        graphics.fill(x - halfWidth - 3, y - 3, x + halfWidth + 3, y + client.font.lineHeight + 1, BACKGROUND_COLOR);
        graphics.centeredText(client.font, text, x, y, CelestiumSlamTarget.colors(target).label());
    }

    /** Sideways only: the beam is as tall as the world. */
    static double distance(BlockPos pos, Vec3 from) {
        return Math.hypot(pos.getX() + 0.5D - from.x, pos.getZ() + 0.5D - from.z);
    }

    static double drawnDistance(double distance, int renderDistanceChunks) {
        return Math.min(distance, renderDistanceChunks * 16 * FAR_BEAM_RENDER_DISTANCE);
    }

    static float beamScale(double drawnDistance) {
        return (float) Math.max(1.0D, drawnDistance / FULL_SIZE_DISTANCE);
    }

    private static Vec3 labelPosition() {
        return new Vec3(marker.getX() + 0.5D, camera.y + distance(marker, camera) * LABEL_HEIGHT, marker.getZ() + 0.5D);
    }
}
