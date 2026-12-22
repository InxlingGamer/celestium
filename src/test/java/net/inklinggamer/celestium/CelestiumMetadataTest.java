package net.inklinggamer.celestium;

import com.google.gson.JsonParser;
import net.inklinggamer.celestium.network.ArmCelestiumShovelSlamPayload;
import net.inklinggamer.celestium.network.OpenCelestiumCraftingPayload;
import net.inklinggamer.celestium.network.ReturnToInventoryPayload;
import net.inklinggamer.celestium.network.BoostCelestiumGlidePayload;
import net.inklinggamer.celestium.network.SyncCelestiumRagePayload;
import net.inklinggamer.celestium.network.SyncCelestiumSlamCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumSpearStunCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumThrustCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumSlamTargetPayload;
import net.inklinggamer.celestium.network.SyncCelestiumTrialChamberMarkerPayload;
import net.inklinggamer.celestium.network.SyncCelestiumWallClimbInputPayload;
import net.inklinggamer.celestium.network.SyncCelestiumWallClimbStatePayload;
import net.inklinggamer.celestium.network.ToggleCelestiumPickaxeAreaModePayload;
import net.inklinggamer.celestium.network.ToggleCelestiumPickaxeEnchantModePayload;
import net.inklinggamer.celestium.network.ToggleCelestiumShovelAreaModePayload;
import net.inklinggamer.celestium.registry.BlockIds;
import net.inklinggamer.celestium.registry.BlockItemIds;
import net.inklinggamer.celestium.registry.ItemIds;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class CelestiumMetadataTest {
    private static final Path GRADLE_PROPERTIES_PATH = Path.of("gradle.properties");

    private CelestiumMetadataTest() {
    }

    public static void main(String[] args) throws Exception {
        assertFabricMetadataUsesCanonicalIdAndCelestiumName();
        assertGradleBuildNamesTheModAndMinecraftVersion();
        assertCanonicalRegistryIds();
        assertCanonicalPacketIds();
        assertGeneratedNamespaceIntegrity();
        assertGeneratedToolTags();
    }

    private static void assertCanonicalRegistryIds() throws IllegalAccessException {
        int itemIds = assertResourceKeysUseCanonicalNamespace(ItemIds.class);
        int blockIds = assertResourceKeysUseCanonicalNamespace(BlockIds.class);
        int blockItemIds = assertResourceKeysUseCanonicalNamespace(BlockItemIds.class);
        assertTrue("Every canonical item ID should be declared", itemIds == 16);
        assertTrue("The canonical block ID should be declared", blockIds == 1);
        assertTrue("The separate canonical block-item ID should be declared", blockItemIds == 1);
    }

    private static int assertResourceKeysUseCanonicalNamespace(Class<?> idsClass) throws IllegalAccessException {
        int count = 0;
        for (Field field : idsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !ResourceKey.class.isAssignableFrom(field.getType())) {
                continue;
            }
            ResourceKey<?> key = (ResourceKey<?>) field.get(null);
            assertTrue("Registry IDs must use the celestium namespace", "celestium".equals(key.identifier().getNamespace()));
            count++;
        }
        return count;
    }

    private static void assertCanonicalPacketIds() {
        List<CustomPacketPayload.Type<?>> packetTypes = List.of(
                ArmCelestiumShovelSlamPayload.ID,
                OpenCelestiumCraftingPayload.ID,
                ReturnToInventoryPayload.ID,
                SyncCelestiumRagePayload.ID,
                SyncCelestiumSlamCooldownPayload.ID,
                SyncCelestiumSpearStunCooldownPayload.ID,
                SyncCelestiumThrustCooldownPayload.ID,
                SyncCelestiumSlamTargetPayload.ID,
                BoostCelestiumGlidePayload.ID,
                SyncCelestiumTrialChamberMarkerPayload.ID,
                SyncCelestiumWallClimbInputPayload.ID,
                SyncCelestiumWallClimbStatePayload.ID,
                ToggleCelestiumPickaxeAreaModePayload.ID,
                ToggleCelestiumPickaxeEnchantModePayload.ID,
                ToggleCelestiumShovelAreaModePayload.ID
        );
        assertTrue("All fifteen custom channels should be covered", packetTypes.size() == 15);
        packetTypes.forEach(type -> assertTrue(
                "Every packet channel must use the celestium namespace",
                "celestium".equals(type.id().getNamespace())
        ));
    }

    private static void assertGeneratedToolTags() throws IOException {
        Path tags = ProjectFiles.of("src", "main", "generated", "data", "celestium", "tags");
        List<String> earth = List.of("minecraft:dirt", "minecraft:grass_block", "minecraft:coarse_dirt", "minecraft:podzol",
                "minecraft:rooted_dirt", "minecraft:mycelium", "minecraft:dirt_path", "minecraft:mud", "minecraft:clay",
                "minecraft:sand", "minecraft:red_sand", "minecraft:gravel", "minecraft:soul_sand", "minecraft:soul_soil");
        assertTag(tags, "block/celestium_shovel_area_mineable", earth);
        assertTag(tags, "block/shovel_bonus_drops", earth);
        assertTag(tags, "block/celestium_hoe_supported_crops", List.of("minecraft:wheat", "minecraft:carrots",
                "minecraft:potatoes", "minecraft:beetroots", "minecraft:nether_wart", "minecraft:torchflower_crop",
                "minecraft:torchflower", "minecraft:pitcher_crop", "minecraft:cocoa", "minecraft:sweet_berry_bush",
                "minecraft:melon_stem", "minecraft:pumpkin_stem", "#minecraft:crops"));
        assertTag(tags, "block/tree_trunks", List.of("#minecraft:logs", "minecraft:mushroom_stem"));
        assertTag(tags, "block/tree_crowns", List.of("#minecraft:leaves", "#minecraft:wart_blocks",
                "minecraft:shroomlight", "minecraft:red_mushroom_block", "minecraft:brown_mushroom_block"));
        Path structures = tags.resolve("worldgen/structure");
        assertTag(structures, "slam_targets/minecraft/overworld", List.of("minecraft:trial_chambers"));
        assertTag(structures, "slam_targets_below_zero/minecraft/overworld", List.of("minecraft:ancient_city"));
        assertTag(structures, "slam_targets/minecraft/the_nether", List.of("minecraft:fortress"));
    }

    private static void assertTag(Path tags, String name, List<String> expected) throws IOException {
        var json = JsonParser.parseString(Files.readString(tags.resolve(name + ".json"))).getAsJsonObject();
        var values = json.getAsJsonArray("values").asList().stream().map(value -> value.getAsString()).toList();
        assertTrue("Unexpected entries in " + name + ": " + values, expected.equals(values));
    }

    private static void assertGeneratedNamespaceIntegrity() throws IOException {
        Path assets = ProjectFiles.of("src", "main", "generated", "assets");
        Path data = ProjectFiles.of("src", "main", "generated", "data");
        assertTrue("Generated assets must use the canonical namespace", Files.isDirectory(assets.resolve("celestium")));
        assertTrue("Generated data must use the canonical namespace", Files.isDirectory(data.resolve("celestium")));
        String formerId = String.join("", "shops", "andtools");
        assertTrue("Generated assets must not retain the former namespace", !Files.exists(assets.resolve(formerId)));
        assertTrue("Generated data must not retain the former namespace", !Files.exists(data.resolve(formerId)));
    }

    private static void assertFabricMetadataUsesCanonicalIdAndCelestiumName() throws IOException {
        // The built file, because the build fills in the version numbers.
        String fabricModJson;
        try (var builtFile = Celestium.class.getResourceAsStream("/fabric.mod.json")) {
            fabricModJson = new String(builtFile.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(
                "Fabric metadata should use the canonical celestium runtime id",
                fabricModJson.contains("\"id\": \"celestium\"")
        );
        assertTrue(
                "Fabric metadata should provide the former dependency id during 1.1.x",
                fabricModJson.contains("\"provides\"")
                        && fabricModJson.contains("\"" + String.join("", "shops", "andtools") + "\"")
        );
        assertTrue(
                "Fabric metadata should link to the issue tracker",
                fabricModJson.contains("\"issues\": \"https://github.com/InxlingGamer/celestium/issues\"")
        );
        String versionProperties = Files.readString(ProjectFiles.of("gradle.properties"));
        String fabricApi = versionProperties.replaceFirst("(?s).*fabric_api_version=([0-9.]+).*", "$1");
        assertTrue(
                "Fabric metadata should require at least the Fabric API that the mod is built and tested with",
                fabricModJson.contains("\"fabric-api\": \">=" + fabricApi + "\"")
        );
        String minecraftRange = versionProperties.replaceFirst("(?s).*minecraft_range=([^\\r\\n]+).*", "$1");
        assertTrue(
                "Fabric metadata should only accept the Minecraft versions that this build is for",
                fabricModJson.contains("\"minecraft\": \"" + minecraftRange + "\"")
        );
        assertTrue(
                "Fabric metadata should present the public mod name as Celestium Ascension",
                fabricModJson.contains("\"name\": \"Celestium Ascension\"")
        );
    }

    private static void assertGradleBuildNamesTheModAndMinecraftVersion() throws IOException {
        String gradleProperties = Files.readString(GRADLE_PROPERTIES_PATH);

        assertTrue(
                "Gradle should build the published artifact as celestium",
                gradleProperties.contains("archives_base_name=celestium")
        );
        assertTrue(
                "Gradle should build version 1.3.0",
                gradleProperties.contains("mod_version=1.3.0")
        );
        assertTrue(
                "The version, and so the jar name, should include the Minecraft version",
                Files.readString(Path.of("build.gradle")).contains("version = \"${project.mod_version}+mc${project.minecraft_label}\"")
        );
    }

    private static void assertTrue(String scenario, boolean condition) {
        if (!condition) {
            throw new AssertionError(scenario);
        }
    }
}
