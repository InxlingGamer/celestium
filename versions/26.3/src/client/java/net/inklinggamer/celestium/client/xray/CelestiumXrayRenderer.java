package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class CelestiumXrayRenderer {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("celestium", "pipeline/vision_lines"))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                    .build());
    private static final RenderType VISION_LINES = RenderType.create("celestium_vision_lines",
            RenderSetup.builder(PIPELINE).createRenderSetup());
    static RenderPipeline pipeline() { return PIPELINE; }
    /** Lines that show through blocks, also with shader packs. */
    public static RenderType lines() { return VISION_LINES; }
    private CelestiumXrayRenderer() {}

    static void render(LevelRenderContext context, List<VisionBatch> batches) {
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
