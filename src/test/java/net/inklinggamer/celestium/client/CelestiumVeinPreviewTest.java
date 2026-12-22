package net.inklinggamer.celestium.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The shape of the vein outline, and the size and place of the Trial Chamber beam. */
public final class CelestiumVeinPreviewTest {
    private CelestiumVeinPreviewTest() {
    }

    public static void main(String[] args) {
        BlockPos start = new BlockPos(-3, 12, 40);
        assertEdges("One block has the 12 edges of a cube", 12, start);
        assertEdges("Two blocks side by side look like one long box", 16, start, start.east());
        assertEdges("Two blocks that touch at an edge keep it, once", 23, start, start.east().above());
        assertEdges("Two blocks that touch at a corner are two cubes", 24, start, start.east().above().north());
        assertEdges("An L shape keeps the inner corner and has no lines on flat faces", 22, start, start.east(), start.above());

        BlockPos chamber = new BlockPos(300, -20, 400);
        assertClose("The distance ignores the height", 500.0D, CelestiumTrialChamberLabel.distance(chamber, new Vec3(0.5D, 200.0D, 0.5D)));
        assertClose("A near beam stands at the chamber", 100.0D, CelestiumTrialChamberLabel.drawnDistance(100.0D, 12));
        assertClose("A far beam is drawn inside the render distance", 144.0D, CelestiumTrialChamberLabel.drawnDistance(5000.0D, 12));
        assertClose("A near beam keeps its size", 1.0D, CelestiumTrialChamberLabel.beamScale(10.0D));
        assertClose("A beam twice as far is twice as wide, so it looks the same", 2.0D,
                CelestiumTrialChamberLabel.beamScale(128.0D) / CelestiumTrialChamberLabel.beamScale(64.0D));
    }

    private static void assertEdges(String scenario, int expected, BlockPos... blocks) {
        int edges = CelestiumVeinPreview.outline(List.of(blocks)).size();
        if (edges != expected) {
            throw new AssertionError(scenario + ": expected " + expected + " edges but got " + edges);
        }
    }

    private static void assertClose(String scenario, double expected, double actual) {
        if (Math.abs(expected - actual) > 0.001D) {
            throw new AssertionError(scenario + ": expected " + expected + " but got " + actual);
        }
    }
}
