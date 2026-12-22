package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.inklinggamer.celestium.client.xray.CelestiumXrayIrisCompat;
import net.inklinggamer.celestium.client.xray.CelestiumXrayRenderer;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumAxeHelper;
import net.inklinggamer.celestium.item.CelestiumTreeHelper;
import net.inklinggamer.celestium.network.RequestCelestiumTreePreviewPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * Outlines every log that the next click with the Celestium Axe fells, in gold (the user's pick, 2026-12-18). The server finds the
 * logs, because only it knows which logs players placed; the client asks about 4 times per second while it looks at a log.
 */
public final class CelestiumTreePreview {
    /** The tree can change while the player keeps looking at the same log. */
    private static final int REFRESH_TICKS = 5;
    private static final float LINE_WIDTH = 2.5F;
    public static final OreColor GOLD = new OreColor(255, 200, 60);

    private static List<BlockPos> blocks = List.of();
    private static List<CelestiumVeinPreview.Edge> outline = List.of();
    /** The log the player looks at, and the one the shown outline belongs to. */
    private static BlockPos target;
    private static BlockPos shownFor;
    private static int ticksUntilRefresh;

    private CelestiumTreePreview() {
    }

    public static void tick(Minecraft client) {
        if (client.player == null || client.level == null
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !CelestiumAxeHelper.isActiveAxe(client.player.getMainHandItem()) || client.player.isShiftKeyDown()
                || !CelestiumSettings.client().treeFelling()
                || !CelestiumTreeHelper.isTrunk(client.level.getBlockState(hit.getBlockPos()))
                || !ClientPlayNetworking.canSend(RequestCelestiumTreePreviewPayload.ID)) {
            reset();
            return;
        }

        BlockPos looked = hit.getBlockPos().immutable();
        if (!looked.equals(target)) {
            target = looked;
            // Another log of the same tree keeps the outline until the answer comes, so it does not blink.
            if (!blocks.contains(looked)) {
                show(null, List.of());
            }
            ticksUntilRefresh = 0;
        }
        if (--ticksUntilRefresh > 0) {
            return;
        }
        ticksUntilRefresh = REFRESH_TICKS;
        ClientPlayNetworking.send(new RequestCelestiumTreePreviewPayload(target));
    }

    /** The server's answer. Answers about a log the player no longer looks at are old. */
    public static void receive(BlockPos pos, List<BlockPos> felled) {
        if (pos.equals(target)) {
            show(pos, felled.size() < 2 ? List.of() : felled);
        }
    }

    private static void show(BlockPos origin, List<BlockPos> felled) {
        if (!felled.equals(blocks)) {
            blocks = felled;
            outline = CelestiumVeinPreview.outline(felled);
        }
        shownFor = felled.isEmpty() ? null : origin;
    }

    public static void render(PoseStack poseStack, Vec3 camera, SubmitNodeCollector collector) {
        BlockPos origin = shownFor;
        List<CelestiumVeinPreview.Edge> edges = outline;
        if (origin == null || edges.isEmpty() || CelestiumXrayIrisCompat.isShadowPass()) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        collector.submitCustomGeometry(poseStack, CelestiumXrayRenderer.lines(), (pose, consumer) ->
                edges.forEach(edge -> draw(pose, consumer, edge, origin)));
        poseStack.popPose();
    }

    /** The logs the click fells, or nothing when there is no tree to show. */
    public static List<BlockPos> blocks() {
        return shownFor == null ? List.of() : blocks;
    }

    /** Also on leaving a world: the logs belong to that world. */
    public static void reset() {
        blocks = List.of();
        outline = List.of();
        target = null;
        shownFor = null;
        ticksUntilRefresh = 0;
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer consumer, CelestiumVeinPreview.Edge edge, BlockPos origin) {
        float x = edge.start().getX() - origin.getX();
        float y = edge.start().getY() - origin.getY();
        float z = edge.start().getZ() - origin.getZ();
        Vector3f direction = new Vector3f(
                edge.axis() == Direction.Axis.X ? 1.0F : 0.0F,
                edge.axis() == Direction.Axis.Y ? 1.0F : 0.0F,
                edge.axis() == Direction.Axis.Z ? 1.0F : 0.0F);
        consumer.addVertex(pose, x, y, z).setColor(GOLD.red(), GOLD.green(), GOLD.blue(), 255).setNormal(pose, direction).setLineWidth(LINE_WIDTH);
        consumer.addVertex(pose, x + direction.x, y + direction.y, z + direction.z)
                .setColor(GOLD.red(), GOLD.green(), GOLD.blue(), 255).setNormal(pose, direction).setLineWidth(LINE_WIDTH);
    }
}
