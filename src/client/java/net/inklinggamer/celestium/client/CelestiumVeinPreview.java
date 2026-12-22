package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.CelestiumXrayIrisCompat;
import net.inklinggamer.celestium.client.xray.CelestiumXrayRenderer;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Outlines every ore that the next click with the Celestium Pickaxe will break, also the ones hidden in the stone, in its Vision color. */
public final class CelestiumVeinPreview {
    /** The vein can change while the player keeps looking at the same ore. */
    private static final int REFRESH_TICKS = 5;
    private static final float LINE_WIDTH = 2.5F;
    /** For ores without a color in Celestium Vision. The same green as the 3x3 outline. */
    private static final OreColor OTHER_ORE = new OreColor(120, 255, 180);

    private static Map<BlockPos, OreColor> blocks = Map.of();
    private static Map<OreColor, List<Edge>> outlines = Map.of();
    private static BlockPos target;
    private static Direction targetFace;
    private static int ticksUntilRefresh;

    private CelestiumVeinPreview() {
    }

    public static void tick(Minecraft client) {
        if (!CelestiumSettings.client().veinMining() || client.player == null || client.level == null || client.gameMode == null
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !CelestiumPickaxeHelper.shouldApplyVeinMining(
                        CelestiumPickaxeHelper.isActivePickaxe(client.player.getMainHandItem()), client.player.isShiftKeyDown())) {
            clear();
            return;
        }

        if (hit.getBlockPos().equals(target) && hit.getDirection() == targetFace && --ticksUntilRefresh > 0) {
            return;
        }

        target = hit.getBlockPos().immutable();
        targetFace = hit.getDirection();
        ticksUntilRefresh = REFRESH_TICKS;
        Map<BlockPos, OreColor> found = new HashMap<>();
        Map<OreColor, List<BlockPos>> byColor = new HashMap<>();
        for (BlockPos pos : findVein(client, target, targetFace)) {
            OreColor color = CelestiumOrePalette.getColor(client.level.getBlockState(pos).getBlock());
            found.put(pos, color == null ? OTHER_ORE : color);
            byColor.computeIfAbsent(found.get(pos), key -> new ArrayList<>()).add(pos);
        }
        if (!found.equals(blocks)) {
            blocks = found;
            outlines = new HashMap<>();
            byColor.forEach((color, ores) -> outlines.put(color, outline(ores)));
        }
    }

    public static void render(PoseStack poseStack, Vec3 camera, SubmitNodeCollector collector) {
        if (outlines.isEmpty() || CelestiumXrayIrisCompat.isShadowPass()) {
            return;
        }

        Map<OreColor, List<Edge>> snapshot = outlines;
        BlockPos origin = target;
        poseStack.pushPose();
        poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        collector.submitCustomGeometry(poseStack, CelestiumXrayRenderer.lines(), (pose, consumer) -> {
            snapshot.forEach((color, edges) -> edges.forEach(edge -> draw(pose, consumer, edge, color, origin)));
        });
        poseStack.popPose();
    }

    /** The outlined blocks with their colors, or nothing when there is no vein to show. */
    public static Map<BlockPos, OreColor> blocks() {
        return blocks;
    }

    /** The color of the ore under the crosshair, while the preview shows. */
    public static OreColor targetColor() {
        BlockPos pos = target;
        return pos == null ? null : blocks.get(pos);
    }

    private static void clear() {
        blocks = Map.of();
        outlines = Map.of();
        target = null;
        targetFace = null;
        ticksUntilRefresh = 0;
    }

    /** The same blocks as CelestiumPickaxeManager.onBlockBroken: the vein of the block, and with 3x3 mining the veins of all nine. */
    private static Set<BlockPos> findVein(Minecraft client, BlockPos center, Direction face) {
        GameType gameMode = client.gameMode.getPlayerMode();
        if (!CelestiumPickaxeHelper.isAreaMiningCenterEligible(client.player, client.level, center, gameMode)) {
            return Set.of();
        }

        ItemStack pickaxe = client.player.getMainHandItem();
        List<BlockPos> starts = new ArrayList<>(List.of(center));
        CelestiumSettings settings = CelestiumSettings.client();
        if (settings.areaMining() && CelestiumPickaxeHelper.isAreaMiningEnabled(pickaxe)) {
            starts.addAll(CelestiumPickaxeHelper.getAreaMiningTargets(client.player, client.level, center, face, gameMode).positions());
        }

        Set<BlockPos> found = new LinkedHashSet<>();
        for (BlockPos start : starts) {
            if (found.size() >= settings.veinMiningLimit()) {
                break;
            }
            if (found.contains(start)) {
                continue;
            }
            for (BlockPos pos : CelestiumPickaxeHelper.getVeinMiningTargets(
                    client.player, client.level, start, client.level.getBlockState(start), gameMode, pickaxe)) {
                if (found.size() < settings.veinMiningLimit()) {
                    found.add(pos);
                }
            }
        }
        found.removeIf(pos -> !client.level.getWorldBorder().isWithinBounds(pos));
        // The game already outlines a single block.
        return found.size() < 2 ? Set.of() : found;
    }

    /** The edges of the whole shape, without the lines between blocks that lie flat against each other. */
    static List<Edge> outline(Collection<BlockPos> blocks) {
        Set<BlockPos> solid = new HashSet<>(blocks);
        Set<Edge> candidates = new LinkedHashSet<>();
        for (BlockPos pos : solid) {
            for (int first = 0; first <= 1; first++) {
                for (int second = 0; second <= 1; second++) {
                    candidates.add(new Edge(pos.offset(0, first, second), Direction.Axis.X));
                    candidates.add(new Edge(pos.offset(first, 0, second), Direction.Axis.Y));
                    candidates.add(new Edge(pos.offset(first, second, 0), Direction.Axis.Z));
                }
            }
        }
        return candidates.stream().filter(edge -> isCorner(edge, solid)).toList();
    }

    private static boolean isCorner(Edge edge, Set<BlockPos> solid) {
        boolean[] filled = new boolean[4];
        int count = 0;
        for (int side = 0; side < 4; side++) {
            int first = -(side & 1);
            int second = -(side >> 1);
            BlockPos pos = switch (edge.axis()) {
                case X -> edge.start().offset(0, first, second);
                case Y -> edge.start().offset(first, 0, second);
                case Z -> edge.start().offset(first, second, 0);
            };
            filled[side] = solid.contains(pos);
            count += filled[side] ? 1 : 0;
        }
        // Two blocks side by side make a flat face. Two blocks that only touch at this edge do not.
        return count == 1 || count == 3 || count == 2 && filled[0] == filled[3];
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer consumer, Edge edge, OreColor color, BlockPos origin) {
        float x = edge.start().getX() - origin.getX();
        float y = edge.start().getY() - origin.getY();
        float z = edge.start().getZ() - origin.getZ();
        Vector3f direction = new Vector3f(
                edge.axis() == Direction.Axis.X ? 1.0F : 0.0F,
                edge.axis() == Direction.Axis.Y ? 1.0F : 0.0F,
                edge.axis() == Direction.Axis.Z ? 1.0F : 0.0F);
        consumer.addVertex(pose, x, y, z).setColor(color.red(), color.green(), color.blue(), 255).setNormal(pose, direction).setLineWidth(LINE_WIDTH);
        consumer.addVertex(pose, x + direction.x, y + direction.y, z + direction.z)
                .setColor(color.red(), color.green(), color.blue(), 255).setNormal(pose, direction).setLineWidth(LINE_WIDTH);
    }

    /** One block long, from the start in the positive direction of the axis. */
    record Edge(BlockPos start, Direction.Axis axis) {
    }
}
