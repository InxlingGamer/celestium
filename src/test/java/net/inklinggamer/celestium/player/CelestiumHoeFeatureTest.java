package net.inklinggamer.celestium.player;

import net.inklinggamer.celestium.item.CelestiumHoeHelper;
import net.inklinggamer.celestium.item.CelestiumHoeHelper.CropStage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.List;

public final class CelestiumHoeFeatureTest {
    private static final ResourceKey<Level> OVERWORLD = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("minecraft", "overworld"));
    private static final ResourceKey<Level> NETHER = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("minecraft", "the_nether"));

    private CelestiumHoeFeatureTest() {
    }

    public static void main(String[] args) {
        assertCropStages();
        assertHorizontalTargetCollection();
        assertGrowthAuraBoundaries();
        assertGrowthAuraWorldFiltering();
    }

    private static void assertCropStages() {
        for (int maxAge : List.of(2, 3, 4, 7)) {
            for (int age = 0; age <= maxAge; age++) {
                CropStage generic = CelestiumHoeHelper.genericStage(age, maxAge);
                assertFalse("Unknown plants cannot be harvested", generic.ripe());
                assertEquals("Unknown plants stop growing at maximum age", age < maxAge, generic.growing());
                CropStage stage = CelestiumHoeHelper.ageStage(age, maxAge);
                assertEquals("Harvest at maximum age", age == maxAge, stage.ripe());
                assertEquals("Boost until maximum age", age < maxAge, stage.growing());
            }
        }
        for (int age = 0; age <= 3; age++) {
            CropStage stage = CelestiumHoeHelper.berryStage(age);
            assertEquals("Berries can be picked from age two", age >= 2, stage.ripe());
            assertEquals("Berries keep growing until age three", age < 3, stage.growing());
        }
        for (int age = 0; age <= 4; age++) {
            CropStage lower = CelestiumHoeHelper.pitcherStage(age, DoubleBlockHalf.LOWER);
            assertEquals("Pitcher ripens at age four", age == 4, lower.ripe());
            assertEquals("Only immature lower halves grow", age < 4, lower.growing());
            CropStage upper = CelestiumHoeHelper.pitcherStage(age, DoubleBlockHalf.UPPER);
            assertFalse("Upper half never harvested separately", upper.ripe());
            assertFalse("Upper half never boosted", upper.growing());
        }
    }

    private static void assertHorizontalTargetCollection() {
        BlockPos center = new BlockPos(0, 64, 0);
        assertEquals("Upper pitcher clicks center on the lower half", center, CelestiumHoeHelper.harvestCenter(center.above(), true));
        assertEquals("Other clicks keep their height", center, CelestiumHoeHelper.harvestCenter(center, false));
        List<BlockPos> targets = CelestiumHoeHelper.getHorizontalArea(center);

        assertTrue("Center crop should be included", targets.contains(center));
        assertTrue("East block on the same plane should be included", targets.contains(center.east()));
        assertTrue("North block on the same plane should be included", targets.contains(center.north()));
        assertTrue("West block on the same plane should be included", targets.contains(center.west()));
        assertFalse("Blocks above the center plane should not be included", targets.contains(center.above()));
        assertEquals("The horizontal area should contain exactly 9 blocks", 9, targets.size());
    }

    private static void assertGrowthAuraBoundaries() {
        assertTrue("A crop exactly 50 blocks away on X should be boosted", CelestiumHoeManager.isWithinGrowthAura(0.5D, 0.5D, new BlockPos(50, 64, 0)));
        assertTrue("A crop exactly 50 blocks away on both X and Z should be boosted", CelestiumHoeManager.isWithinGrowthAura(0.5D, 0.5D, new BlockPos(50, 64, 50)));
        assertFalse("A crop beyond 50 blocks on X should not be boosted", CelestiumHoeManager.isWithinGrowthAura(0.5D, 0.5D, new BlockPos(51, 64, 0)));
        assertFalse("A crop beyond 50 blocks on Z should not be boosted", CelestiumHoeManager.isWithinGrowthAura(0.5D, 0.5D, new BlockPos(0, 64, 51)));
    }

    private static void assertGrowthAuraWorldFiltering() {
        List<CelestiumHoeManager.ActiveHolder> holders = List.of(
                new CelestiumHoeManager.ActiveHolder(OVERWORLD, 0.5D, 0.5D),
                new CelestiumHoeManager.ActiveHolder(OVERWORLD, 10.5D, 10.5D)
        );

        assertTrue(
                "At least one overlapping holder in the same world should boost the crop",
                CelestiumHoeManager.anyHolderBoostsCrop(OVERWORLD, new BlockPos(10, 64, 10), holders)
        );
        assertFalse(
                "Holders in a different world should not boost the crop",
                CelestiumHoeManager.anyHolderBoostsCrop(NETHER, new BlockPos(10, 64, 10), holders)
        );
    }

    private static void assertTrue(String scenario, boolean condition) {
        if (!condition) {
            throw new AssertionError(scenario);
        }
    }

    private static void assertFalse(String scenario, boolean condition) {
        if (condition) {
            throw new AssertionError(scenario);
        }
    }

    private static void assertEquals(String scenario, Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(scenario + " expected " + expected + " but got " + actual);
        }
    }
}
