package net.inklinggamer.celestium.migration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.inklinggamer.celestium.ProjectFiles;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CelestiumMigrationTest {
    private CelestiumMigrationTest() {
    }

    public static void main(String[] args) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertComponentPatchIsPreserved();
        assertBlockReplacementIsIdempotent();
        assertProgressTransferDoesNotAwardRewards();
        assertCompatibilityResourcesAreIsolated();
        assertLegacyAdvancementsOnlyHoldOldProgress();
    }

    private static void assertLegacyAdvancementsOnlyHoldOldProgress() throws IOException {
        Path root = Path.of("src", "main", "resources", "data");
        try (var files = Files.list(root.resolve(LegacyContentBridge.LEGACY_MOD_ID).resolve("advancement/celestium"))) {
            var paths = files.toList();
            assertTrue("All seven legacy advancements must stay loadable so saved progress is not dropped", paths.size() == 7);
            for (Path path : paths) {
                JsonObject legacy = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                assertTrue(path + " must not show a toast, chat message or tab", !legacy.has("display"));
                assertTrue(path + " must not grant a reward", !legacy.has("rewards"));
                legacy.getAsJsonObject("criteria").entrySet().forEach(criterion -> assertTrue(
                        path + " must not be earnable in play",
                        "minecraft:impossible".equals(criterion.getValue().getAsJsonObject().get("trigger").getAsString())));
            }
        }
    }

    private static void assertComponentPatchIsPreserved() throws IOException {
        String source = bridgeSource();
        assertTrue(
                "The canonical stack should preserve count and the complete component patch",
                source.contains("canonical.builtInRegistryHolder(), stack.getCount(), stack.getComponentsPatch()")
        );
    }

    private static void assertBlockReplacementIsIdempotent() {
        assertTrue(
                "A legacy block should become the canonical block",
                LegacyContentBridge.convertBlockState(Blocks.DIRT.defaultBlockState(), Blocks.DIRT, Blocks.DIAMOND_BLOCK).is(Blocks.DIAMOND_BLOCK)
        );
        assertTrue(
                "A canonical block should remain unchanged on later passes",
                LegacyContentBridge.convertBlockState(Blocks.DIAMOND_BLOCK.defaultBlockState(), Blocks.DIRT, Blocks.DIAMOND_BLOCK).is(Blocks.DIAMOND_BLOCK)
        );
    }

    private static void assertProgressTransferDoesNotAwardRewards() throws IOException {
        String source = bridgeSource();
        assertTrue("Advancement progress should be copied directly", source.contains("newProgress.grantProgress(criterion)"));
        assertTrue("Migration must not call the reward-awarding advancement API", !source.contains("playerAdvancements.award("));
        assertTrue("Recipe progress should move to the canonical key", source.contains("player.getRecipeBook().add(canonical)"));
        assertTrue("The legacy recipe key should be removed after transfer", source.contains("player.getRecipeBook().remove(legacy)"));
    }

    private static String bridgeSource() throws IOException {
        return Files.readString(ProjectFiles.of(
                "src", "main", "java", "net", "inklinggamer", "celestium", "migration", "LegacyContentBridge.java"));
    }

    private static void assertCompatibilityResourcesAreIsolated() throws IOException {
        Path legacyData = Path.of("src", "main", "resources", "data", LegacyContentBridge.LEGACY_MOD_ID);
        Path legacyAssets = Path.of("src", "main", "resources", "assets", LegacyContentBridge.LEGACY_MOD_ID);
        assertTrue("Legacy data should be isolated in its compatibility namespace", Files.isDirectory(legacyData));
        assertTrue("Legacy assets should be isolated in its compatibility namespace", Files.isDirectory(legacyAssets));
        assertTrue("The canonical namespace should exist", Files.isDirectory(Path.of("src", "main", "resources", "data", "celestium")));
    }

    private static void assertTrue(String scenario, boolean condition) {
        if (!condition) {
            throw new AssertionError(scenario);
        }
    }
}
