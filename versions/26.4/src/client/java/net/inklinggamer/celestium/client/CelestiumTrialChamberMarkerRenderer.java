package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.inklinggamer.celestium.client.xray.CelestiumXrayIrisCompat;
import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Draws the beacon beam for every Ground Slam target. */
public final class CelestiumTrialChamberMarkerRenderer {
    private static final float THICKNESS = 2.0F;
    private static final int ANIMATION_TICKS = 40;
    private static final int PIECE_HEIGHT = 16;

    private CelestiumTrialChamberMarkerRenderer() {
    }

    public static void render(LevelSubmitContext context, BlockPos pos, Identifier target) {
        Minecraft client = Minecraft.getInstance();
        var camera = context.levelState().cameraRenderState;
        CelestiumTrialChamberLabel.update(pos, camera, target);
        if (pos == null || client.level == null || CelestiumXrayIrisCompat.isShadowPass()) {
            return;
        }

        Vec3 cameraPos = camera.pos;
        double distance = CelestiumTrialChamberLabel.distance(pos, cameraPos);
        double drawn = CelestiumTrialChamberLabel.drawnDistance(distance, client.options.getEffectiveRenderDistance());
        double closer = distance > 0.0D ? drawn / distance : 1.0D;
        float scale = THICKNESS * CelestiumTrialChamberLabel.beamScale(drawn);
        float time = Math.floorMod(client.level.getGameTime(), ANIMATION_TICKS) + client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = context.poseStack();

        poseStack.pushPose();
        // The game's beam is centered on the middle of the block, half a block from its corner.
        poseStack.translate(
                (pos.getX() + 0.5D - cameraPos.x) * closer - 0.5D,
                client.level.getMinY() - cameraPos.y,
                (pos.getZ() + 0.5D - cameraPos.z) * closer - 0.5D);
        // In short pieces: some shader packs calculate fog only at the ends of each piece, and would hide one long beam.
        int beamColor = CelestiumSlamTarget.colors(target).beam();
        for (int bottom = 0; bottom < client.level.getHeight(); bottom += PIECE_HEIGHT) {
            BeaconRenderer.submitBeaconBeam(poseStack, context.submitNodeCollector(), BeaconRenderer.BEAM_LOCATION,
                    1.0F, time, bottom, PIECE_HEIGHT, beamColor,
                    BeaconRenderer.SOLID_BEAM_RADIUS * scale, BeaconRenderer.BEAM_GLOW_RADIUS * scale);
        }
        poseStack.popPose();
    }
}
