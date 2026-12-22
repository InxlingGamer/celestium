package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class CelestiumXrayRenderer {
    private static final RenderPipeline PIPELINE = RenderPipelines.lines(new RenderPipelines.LinesParameters(
            new LineRenderPipelineVariant("celestium_vision", ColorTargetState.DEFAULT,
                    new DepthStencilState(CompareOp.ALWAYS_PASS, false), false), null));
    private static final RenderType VISION_LINES = RenderType.create("celestium_vision_lines",
            RenderSetup.nonOitBuilder(PIPELINE).createRenderSetup());
    static RenderPipeline pipeline() { return PIPELINE; }
    /** Lines that show through blocks, also with shader packs. */
    public static RenderType lines() { return VISION_LINES; }
    private CelestiumXrayRenderer() {}

    static void render(LevelSubmitContext context, List<VisionBatch> batches) {
        PoseStack poses = context.poseStack();
        var camera = context.levelState().cameraRenderState;
        Vec3 pos = camera.pos;
        for (int i = 0; i < batches.size(); i++) {
            VisionBatch batch = batches.get(i);
            if (!camera.cullFrustum.isVisible(batch.bounds)) continue;
            poses.pushPose();
            poses.translate(batch.x - pos.x, batch.y - pos.y, batch.z - pos.z);
            context.submitNodeCollector().submitCustomGeometry(poses, VISION_LINES, batch);
            poses.popPose();
        }
    }
}
