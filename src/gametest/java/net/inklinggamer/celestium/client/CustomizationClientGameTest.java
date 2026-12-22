package net.inklinggamer.celestium.client;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.CelestiumOreColorScreen;
import net.inklinggamer.celestium.client.xray.CelestiumOreColorsScreen;
import net.inklinggamer.celestium.client.xray.CelestiumOreFilterScreen;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.inklinggamer.celestium.client.xray.VisionClientGameTest;
import net.inklinggamer.celestium.client.xray.VisionOutlineClientGameTest;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumHoeHelper;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.inklinggamer.celestium.player.CelestiumStatistics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * Phase 11 of 1.3: the server switches and the vein limit, the data pack tags, own ore colors and the colorblind-safe preset,
 * the personal Vision range, and Celestium's statistics in the Statistics screen.
 */
public final class CustomizationClientGameTest implements FabricClientGameTest {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("celestium-server.properties");
    private static final Path CLIENT_FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties");
    private static final String ALL_OFF = "veinMining=false\nveinMiningLimit=128\nareaMining=false\ndoubleJump=false\nglideBoost=false\nwallClimb=false\nsculkSymbiote=false\n";
    /** Standing spot of every scene: a flat world's floor is at Y -61. */
    private static final int FLOOR = -60;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private String scene = "";
    private int checks;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(6);
        });
        context.getInput().resizeWindow(854, 480);
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        context.runOnClient(client -> resetClientOptions());
        deleteConfig();
        try {
            if (!FabricLoader.getInstance().isModLoaded("iris")) {
                TestWorldSave save;
                scene = "defaults";
                try (TestSingleplayerContext world = flatWorld()) {
                    save = world.getWorldSave();
                    step("no new entries in synced registries", this::checkRegistries);
                    step("switches on", () -> checkSwitches(true, 128));
                    step("ore colors", this::checkOreColors);
                    step("color screens", this::checkColorScreens);
                    step("personal Vision range", this::checkVisionRange);
                    step("statistics", this::checkStatistics);
                }
                scene = "reopened";
                try (TestSingleplayerContext world = save.open()) {
                    server = world.getServer();
                    context.waitTicks(40);
                    step("statistics are saved with the player", this::checkStatisticsSaved);
                }
                scene = "everything off";
                writeConfig(ALL_OFF);
                try (TestSingleplayerContext world = flatWorld()) {
                    step("the settings arrived", () -> check("the player got them: " + CelestiumSettings.client(), !CelestiumSettings.client().veinMining()
                            && !CelestiumSettings.client().areaMining() && !CelestiumSettings.client().sculkSymbiote()));
                    step("switches off", () -> checkSwitches(false, 128));
                }
                scene = "vein limit 4";
                writeConfig("veinMiningLimit=4\n");
                try (TestSingleplayerContext world = flatWorld()) {
                    step("vein limit", () -> checkVein(true, 4));
                }
                deleteConfig();
                scene = "data pack";
                try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> settings.setSeed("celestium")).create()) {
                    server = world.getServer();
                    run("gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamemode survival @a", "effect give @a resistance infinite 4 true",
                            "effect give @a saturation infinite 4 true", "forceload add -6 -6 6 6");
                    context.waitTicks(60);
                    step("slam statistic", this::checkSlamStatistic);
                    step("data pack tags", this::checkTags);
                }
            } else {
                scene = "shader packs";
                try (TestSingleplayerContext world = flatWorld()) {
                    step("colors with every shader pack", () -> checkColorPixels(true));
                }
            }
        } finally {
            deleteConfig();
            context.runOnClient(client -> resetClientOptions());
            releaseKeys();
        }
        log("checks: " + checks + ", failed: " + failures.size());
        if (!failures.isEmpty()) {
            throw new AssertionError("Customization is wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private TestSingleplayerContext flatWorld() {
        TestSingleplayerContext world = context.worldBuilder().create();
        server = world.getServer();
        run("gamerule spawn_mobs false", "gamerule advance_time false", "time set 6000", "gamerule show_advancement_messages false", "gamerule random_tick_speed 0",
                "gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 4 true", "forceload add -16 -16 16 16");
        context.waitTicks(40);
        return world;
    }

    // ---------- registries ----------

    /** Any Celestium entry in a registry that Fabric syncs would make this server refuse Celestium 1.2.0 players. */
    private void checkRegistries() {
        check("no Celestium statistic in Minecraft's statistics registry (Fabric syncs it)",
                BuiltInRegistries.CUSTOM_STAT.keySet().stream().noneMatch(id -> id.getNamespace().equals("celestium")));
    }

    // ---------- server switches ----------

    private void checkSwitches(boolean on, int limit) {
        checkVein(on, limit);
        checkArea(on);
        checkToggle(on);
        checkDoubleJump(on);
        checkGlideBoost(on);
        checkWallClimb(on);
        checkSymbiote(on);
        checkTooltips(on);
    }

    /** A line of 10 iron ores going away from the player; the click breaks the first. */
    private void checkVein(boolean veinMining, int limit) {
        room();
        run("fill 0 " + (FLOOR + 1) + " 3 0 " + (FLOOR + 1) + " 12 iron_ore", "item replace entity @a weapon.mainhand with celestium:celestium_pickaxe");
        look(0.5D, FLOOR + 1.5D, 3.0D);
        context.waitTicks(10);
        int preview = context.computeOnClient(client -> CelestiumVeinPreview.blocks().size());
        int expected = veinMining ? Math.min(10, limit) : 0;
        check("the vein preview shows " + expected + " ores (" + preview + ")", preview == expected);
        long before = statistic(CelestiumStatistics.Stat.ORES_VEIN_MINED);
        breakBlock(new BlockPos(0, FLOOR + 1, 3), false);
        int broken = server.computeOnServer(minecraft -> {
            int air = 0;
            for (int z = 3; z <= 12; z++) {
                air += minecraft.overworld().getBlockState(new BlockPos(0, FLOOR + 1, z)).isAir() ? 1 : 0;
            }
            return air;
        });
        int breaks = veinMining ? Math.min(10, limit) : 1;
        check("one click breaks " + breaks + " of the 10 ores (" + broken + ")", broken == breaks);
        long counted = statistic(CelestiumStatistics.Stat.ORES_VEIN_MINED) - before;
        check("the statistic counts " + (veinMining ? breaks : 0) + " vein-mined ores (" + counted + ")", counted == (veinMining ? breaks : 0));
    }

    /** A pickaxe saved with 3x3 on, against a stone wall. */
    private void checkArea(boolean areaMining) {
        room();
        run("item replace entity @a weapon.mainhand with celestium:celestium_pickaxe[custom_data={AreaMiningEnabled:1b}]");
        look(0.5D, FLOOR + 2.5D, 4.0D);
        context.waitTicks(10);
        breakBlock(new BlockPos(0, FLOOR + 2, 4), false);
        int broken = server.computeOnServer(minecraft -> {
            int air = 0;
            for (int x = -1; x <= 1; x++) {
                for (int y = FLOOR + 1; y <= FLOOR + 3; y++) {
                    air += minecraft.overworld().getBlockState(new BlockPos(x, y, 4)).isAir() ? 1 : 0;
                }
            }
            return air;
        });
        check((areaMining ? "3x3 mining breaks 9" : "with 3x3 off on the server the saved 3x3 mode breaks 1") + " (" + broken + ")", broken == (areaMining ? 9 : 1));
    }

    /** Right-click on stone with the tools: 3x3 on or off, or nothing at all. */
    private void checkToggle(boolean areaMining) {
        for (String tool : List.of("celestium_pickaxe", "celestium_shovel")) {
            room();
            run("item replace entity @a weapon.mainhand with celestium:" + tool);
            look(0.5D, FLOOR + 2.5D, 4.0D);
            context.waitTicks(10);
            use();
            boolean toggled = server.computeOnServer(minecraft -> tool.equals("celestium_pickaxe")
                    ? CelestiumPickaxeHelper.isAreaMiningEnabled(player(minecraft).getMainHandItem())
                    : CelestiumShovelHelper.isAreaMiningEnabled(player(minecraft).getMainHandItem()));
            check("right-click with the " + tool + (areaMining ? " turns 3x3 on" : " changes nothing"), toggled == areaMining);
        }
    }

    private void checkDoubleJump(boolean doubleJump) {
        room();
        run("item replace entity @a armor.legs with celestium:celestium_leggings");
        context.waitTicks(10);
        boolean ready = server.computeOnServer(minecraft -> CelestiumLeggingsManager.hasActiveFlightPermission(player(minecraft)));
        boolean mayFly = server.computeOnServer(minecraft -> player(minecraft).getAbilities().mayfly);
        check("the leggings " + (doubleJump ? "give" : "give no") + " double jump", ready == doubleJump && mayFly == doubleJump);
        // The packet a client sends for the second jump (a 1.2.0 client sends the same), in the air.
        run("tp @a 0.5 " + (FLOOR + 3) + " 0.5");
        context.waitTicks(2);
        boolean jumped = server.computeOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            player.setDeltaMovement(Vec3.ZERO);
            net.minecraft.world.entity.player.Abilities abilities = new net.minecraft.world.entity.player.Abilities();
            abilities.flying = true;
            CelestiumLeggingsManager.handleFlightToggle(player, new net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket(abilities));
            return player.getDeltaMovement().y > 0.5D;
        });
        check("the double jump packet " + (doubleJump ? "launches the player" : "does nothing"), jumped == doubleJump);
        run("tp @a 0.5 " + FLOOR + " 0.5");
        // The glide boost shares the 3 s cooldown.
        context.waitTicks(70);
        run("item replace entity @a armor.legs with air");
    }

    private void checkGlideBoost(boolean glideBoost) {
        run("clear @a", "item replace entity @a armor.chest with celestium:celestium_elytra_chestplate", "item replace entity @a armor.legs with celestium:celestium_leggings",
                "tp @a 0.5 260 0.5 0 10");
        context.waitTicks(8);
        context.getInput().holdKeyFor(options -> options.keyJump, 1);
        context.waitTicks(15);
        check("scene: gliding", context.computeOnClient(client -> client.player.isFallFlying()));
        Vec3 before = context.computeOnClient(client -> client.player.getDeltaMovement());
        context.getInput().holdKeyFor(options -> options.keyJump, 1);
        context.waitTicks(3);
        Vec3 after = context.computeOnClient(client -> client.player.getDeltaMovement());
        double gained = horizontal(after).length() - horizontal(before).length();
        check(String.format("jump while gliding %s (%.2f blocks per tick more)", glideBoost ? "pushes forward" : "gives no push", gained),
                glideBoost ? gained > 0.6D : gained < 0.2D);
        boolean allowed = server.computeOnServer(minecraft -> CelestiumLeggingsManager.canGlideBoost(player(minecraft)));
        check("the server " + (glideBoost ? "allows" : "refuses") + " the boost", allowed == glideBoost);
        run("tp @a 0.5 " + FLOOR + " 0.5", "clear @a");
        context.waitFor(client -> client.player.onGround() && !client.player.isFallFlying());
    }

    /** Sneak and forward against a wall 5 blocks high. */
    private void checkWallClimb(boolean wallClimb) {
        room();
        run("item replace entity @a armor.feet with celestium:celestium_boots", "tp @a 0.5 " + FLOOR + " 3.69 0 0");
        context.waitTicks(10);
        double start = context.computeOnClient(client -> client.player.getY());
        context.getInput().holdKey(options -> options.keyShift);
        context.getInput().holdKey(options -> options.keyUp);
        context.waitTicks(30);
        double end = context.computeOnClient(client -> client.player.getY());
        releaseKeys();
        context.waitTicks(20);
        check(String.format("sneak and forward at a wall %s (%.2f blocks up)", wallClimb ? "climbs" : "does not climb", end - start),
                wallClimb ? end - start > 2.0D : end - start < 0.5D);
        run("item replace entity @a armor.feet with air");
    }

    private void checkSymbiote(boolean symbiote) {
        run("clear @a", "effect clear @a");
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            player.totalExperience = 0;
            player.giveExperiencePoints(100);
        });
        run("item replace entity @a hotbar.1 with celestium:skulk_venom");
        context.waitTicks(50);
        boolean buffs = server.computeOnServer(minecraft -> player(minecraft).hasEffect(MobEffects.STRENGTH));
        int paid = 100 - server.computeOnServer(minecraft -> player(minecraft).totalExperience);
        boolean wither = server.computeOnServer(minecraft -> player(minecraft).hasEffect(MobEffects.WITHER));
        check("the Symbiote in the hotbar " + (symbiote ? "gives buffs and takes XP" : "does nothing") + " (" + paid + " XP taken)",
                symbiote ? buffs && paid >= 4 : !buffs && !wither && paid == 0);
        run("clear @a", "effect clear @a");
    }

    private void checkTooltips(boolean on) {
        context.getInput().holdShift();
        context.waitTick();
        Map<String, List<String>> tips = context.computeOnClient(client -> Map.of(
                "pickaxe", tooltip(client, ModItems.CELESTIUM_PICKAXE),
                "shovel", tooltip(client, ModItems.CELESTIUM_SHOVEL),
                "leggings", tooltip(client, ModItems.CELESTIUM_LEGGINGS),
                "elytra", tooltip(client, ModItems.CELESTIUM_ELYTRA_CHESTPLATE),
                "boots", tooltip(client, ModItems.CELESTIUM_BOOTS),
                "symbiote", tooltip(client, ModItems.SKULK_VENOM)));
        context.getInput().releaseShift();
        context.waitTick();
        List<String> pickaxe = tips.get("pickaxe");
        check("pickaxe tooltip " + pickaxe, on
                ? pickaxe.contains("Breaks a whole ore vein at once") && pickaxe.contains("Can mine 3x3, with Fortune or Silk Touch") && pickaxe.contains("3x3 Mining: OFF")
                : !pickaxe.contains("Breaks a whole ore vein at once") && pickaxe.contains("Mines with Fortune or Silk Touch")
                        && pickaxe.stream().noneMatch(line -> line.contains("3x3")) && pickaxe.stream().noneMatch(line -> line.contains("no vein mining")));
        List<String> shovel = tips.get("shovel");
        check("shovel tooltip " + shovel, on
                ? shovel.contains("Digs 3x3 and can find gold, iron and diamonds") && shovel.contains("3x3 Excavation: OFF")
                : shovel.contains("Can find gold, iron and diamonds while digging") && shovel.stream().noneMatch(line -> line.contains("3x3"))
                        && shovel.stream().anyMatch(line -> line.contains("Ground Slam")));
        List<String> leggings = tips.get("leggings");
        check("leggings tooltip " + leggings, on
                ? leggings.contains("Double jump, and swim as fast as a dolphin") && leggings.stream().anyMatch(line -> line.contains("double jump"))
                        && leggings.stream().anyMatch(line -> line.contains("boost"))
                : leggings.contains("Swim as fast as a dolphin") && leggings.stream().noneMatch(line -> line.toLowerCase().contains("double jump"))
                        && leggings.stream().noneMatch(line -> line.contains("boost")) && leggings.stream().anyMatch(line -> line.contains("crafting")));
        List<String> elytra = tips.get("elytra");
        check("Elytra Chestplate tooltip " + elytra, elytra.stream().anyMatch(line -> line.contains("boost")) == on);
        List<String> boots = tips.get("boots");
        check("boots tooltip " + boots, on
                ? boots.contains("Climb walls and walk on powder snow") && boots.stream().anyMatch(line -> line.contains("climb"))
                : boots.contains("Walk on powder snow") && boots.stream().noneMatch(line -> line.toLowerCase().contains("climb"))
                        && boots.contains("Wardens and sculk cannot hear your steps"));
        List<String> symbiote = tips.get("symbiote");
        check("Symbiote tooltip " + symbiote, symbiote.contains("A needy little symbiote from the Deep Dark.")
                && symbiote.stream().anyMatch(line -> line.contains("XP")) == on);
    }

    private static List<String> tooltip(Minecraft client, net.minecraft.world.item.Item item) {
        return Screen.getTooltipFromItem(client, new ItemStack(item)).stream().map(Component::getString).toList();
    }

    // ---------- ore colors and Vision range ----------

    private void checkOreColors() {
        context.runOnClient(client -> resetClientOptions());
        OreColor iron = color(Blocks.IRON_ORE);
        check("iron has its default color " + iron, iron.equals(new OreColor(196, 196, 196)));
        context.runOnClient(client -> CelestiumClientOptions.setOreColorPreset(CelestiumClientOptions.OreColorPreset.COLORBLIND));
        check("the colorblind preset: gold " + color(Blocks.GOLD_ORE) + ", redstone " + color(Blocks.REDSTONE_ORE) + ", lapis " + color(Blocks.LAPIS_ORE),
                color(Blocks.GOLD_ORE).equals(new OreColor(240, 228, 66)) && color(Blocks.REDSTONE_ORE).equals(new OreColor(255, 92, 92))
                        && color(Blocks.LAPIS_ORE).equals(new OreColor(110, 123, 255)) && color(Blocks.DEEPSLATE_GOLD_ORE).equals(color(Blocks.NETHER_GOLD_ORE)));
        // Iron and quartz share white in the preset: the second is one step of blue off, so the ore counter keeps them apart.
        OreColor quartz = color(Blocks.NETHER_QUARTZ_ORE);
        check("iron " + color(Blocks.IRON_ORE) + " and quartz " + quartz + " are not exactly the same", !color(Blocks.IRON_ORE).equals(quartz)
                && Math.abs(quartz.blue() - color(Blocks.IRON_ORE).blue()) == 1);
        context.runOnClient(client -> CelestiumClientOptions.setCustomOreColor("gold", new OreColor(10, 20, 30)));
        check("an own color wins over the preset, for every gold ore", color(Blocks.GOLD_ORE).equals(new OreColor(10, 20, 30))
                && color(Blocks.DEEPSLATE_GOLD_ORE).equals(new OreColor(10, 20, 30)) && color(Blocks.NETHER_GOLD_ORE).equals(new OreColor(10, 20, 30)));
        String file = text(CLIENT_FILE);
        check("the client file keeps the preset and the color", file.contains("oreColorPreset=colorblind") && file.contains("oreColors=gold\\:0a141e"));
        context.runOnClient(client -> CelestiumClientOptions.setCustomOreColor("iron", new OreColor(10, 20, 30)));
        check("two ores with the same own color still differ by one step: " + color(Blocks.IRON_ORE) + ", " + color(Blocks.GOLD_ORE),
                !color(Blocks.IRON_ORE).equals(color(Blocks.GOLD_ORE)));
        Map<String, OreColor> parsed = context.computeOnClient(client -> CelestiumClientOptions.readColors("gold:zzzzzz, iron:FF0000 ,:123456,tin,copper:12345,emerald:00ff00:1"));
        check("wrong entries in the file are left out: " + parsed, parsed.equals(Map.of("iron", new OreColor(255, 0, 0))));
        context.runOnClient(client -> resetClientOptions());
        check("reset: iron and gold have their default colors again", color(Blocks.IRON_ORE).equals(new OreColor(196, 196, 196))
                && color(Blocks.GOLD_ORE).equals(new OreColor(255, 215, 0)));
        checkColorPixels(false);
    }

    /** The screens with their real buttons: Z screen, Ore Colors, the picker. */
    private void checkColorScreens() {
        context.runOnClient(client -> resetClientOptions());
        context.runOnClient(client -> CelestiumSettingsScreen.show(new CelestiumOreFilterScreen(null)));
        context.waitTicks(5);
        press("Ore Colors...");
        check("Ore Colors... opens the colors", screen() instanceof CelestiumOreColorsScreen);
        press("Colors: Default");
        check("the Colors button switches to the colorblind preset", context.computeOnClient(client -> CelestiumClientOptions.oreColorPreset())
                == CelestiumClientOptions.OreColorPreset.COLORBLIND && color(Blocks.GOLD_ORE).equals(new OreColor(240, 228, 66)));
        press("Diamond Ore");
        check("an ore opens its color", screen() instanceof CelestiumOreColorScreen);
        context.runOnClient(client -> ((EditBox) find(GameVersion.screen(client), EditBox.class::isInstance)).setValue("#123456"));
        context.waitTick();
        check("typing a color code sets it: " + color(Blocks.DIAMOND_ORE), color(Blocks.DIAMOND_ORE).equals(new OreColor(0x12, 0x34, 0x56)));
        context.runOnClient(client -> ((EditBox) find(GameVersion.screen(client), EditBox.class::isInstance)).setValue("#12"));
        context.waitTick();
        check("half a code changes nothing", color(Blocks.DIAMOND_ORE).equals(new OreColor(0x12, 0x34, 0x56)));
        GameVersion.takeScreenshot(context, "customization-picker");
        press("Preset Color");
        check("Preset Color gives the preset back: " + color(Blocks.DIAMOND_ORE), color(Blocks.DIAMOND_ORE).equals(new OreColor(153, 221, 255)));
        context.runOnClient(client -> CelestiumClientOptions.setCustomOreColor("coal", new OreColor(1, 2, 3)));
        context.runOnClient(client -> CelestiumSettingsScreen.show(new CelestiumOreColorsScreen(null)));
        context.waitTicks(5);
        check("an own color is marked with a star", context.computeOnClient(client -> widgetText(GameVersion.screen(client), "Coal Ore")).endsWith("*"));
        GameVersion.takeScreenshot(context, "customization-ore-colors");
        press("Reset All Colors");
        check("Reset All Colors clears the own colors", color(Blocks.COAL_ORE).equals(new OreColor(204, 121, 167)));
        context.runOnClient(client -> GameVersion.setScreen(client, null));
        context.runOnClient(client -> resetClientOptions());
    }

    /** A gold ore 3 blocks away and a diamond ore 10 blocks away, both in stone. */
    private void checkVisionRange() {
        run("fill -12 " + (FLOOR - 1) + " -12 12 " + (FLOOR + 8) + " 12 stone", "fill -1 " + FLOOR + " -1 1 " + (FLOOR + 2) + " 1 air",
                "setblock 3 " + FLOOR + " 0 gold_ore", "setblock -10 " + FLOOR + " 0 diamond_ore", "tp @a 0.5 " + FLOOR + " 0.5 0 0",
                "item replace entity @a armor.head with celestium:celestium_helmet");
        context.waitTicks(20);
        vision(true);
        context.waitTicks(20);
        check("server limit 16: both ores counted (" + counts() + ")", counts().equals("gold 1, diamond 1"));
        context.runOnClient(client -> CelestiumClientOptions.setVisionRange(5));
        context.waitTicks(20);
        check("own range 5: only the near ore (" + counts() + ")", counts().equals("gold 1"));
        check("the file keeps the range", text(CLIENT_FILE).contains("visionRange=5"));
        context.runOnClient(client -> CelestiumClientOptions.setVisionRange(40));
        context.waitTicks(20);
        check("own range 40 stays at the server's 16 (" + counts() + ")", counts().equals("gold 1, diamond 1")
                && context.computeOnClient(client -> CelestiumClientOptions.effectiveVisionRange(16)) == 16);
        context.runOnClient(client -> CelestiumClientOptions.setVisionRange(0));
        String slider = context.computeOnClient(client -> new CelestiumVisionRangeSlider(310).getMessage().getString());
        check("the slider names the server limit: " + slider, slider.equals("Vision Range: 16 blocks (server limit)"));
        context.runOnClient(client -> CelestiumClientOptions.setVisionRange(7));
        slider = context.computeOnClient(client -> new CelestiumVisionRangeSlider(310).getMessage().getString());
        check("and the own range: " + slider, slider.equals("Vision Range: 7 blocks"));
        context.runOnClient(client -> CelestiumClientOptions.setVisionRange(0));
        vision(false);
        run("item replace entity @a armor.head with air", "fill -12 " + (FLOOR - 1) + " -12 12 " + (FLOOR + 8) + " 12 air", "fill -12 " + (FLOOR - 1) + " -12 12 " + (FLOOR - 1) + " 12 grass_block");
    }

    /**
     * Eight ores behind a stone wall: Vision with the default colors, with the colorblind preset and with one own color.
     * Only the colors may change: the outlines are still all there, with every shader pack too.
     */
    private void checkColorPixels(boolean everyPack) {
        String[] ores = {"coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore", "lapis_ore", "emerald_ore", "diamond_ore"};
        run("fill -9 " + FLOOR + " 4 9 " + (FLOOR + 5) + " 9 stone");
        for (int i = 0; i < ores.length; i++) {
            run("fill " + (-7 + 2 * i) + " " + (FLOOR + 1) + " 7 " + (-7 + 2 * i) + " " + (FLOOR + 2) + " 7 " + ores[i]);
        }
        run("item replace entity @a armor.head with celestium:celestium_helmet", "tp @a 0.5 " + FLOOR + " 0.5 0 -5");
        context.waitTicks(40);
        List<String> packs = new ArrayList<>();
        packs.add(null);
        if (everyPack) {
            packs.addAll(VisionOutlineClientGameTest.shaderPacks());
        }
        for (String pack : packs) {
            String name = pack == null ? "shaders off" : pack;
            if (everyPack) {
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                context.waitTicks(60);
            }
            vision(false);
            context.waitTicks(10);
            BufferedImage off = picture("off", name);
            vision(true);
            context.waitTicks(20);
            BufferedImage standard = picture("default", name);
            context.runOnClient(client -> CelestiumClientOptions.setOreColorPreset(CelestiumClientOptions.OreColorPreset.COLORBLIND));
            context.waitTicks(20);
            BufferedImage colorblind = picture("colorblind", name);
            context.runOnClient(client -> CelestiumClientOptions.setCustomOreColor("gold", new OreColor(255, 0, 255)));
            context.waitTicks(20);
            BufferedImage own = picture("own-gold", name);
            context.runOnClient(client -> resetClientOptions());
            int outlines = changed(off, standard);
            int preset = changed(off, colorblind);
            int recolored = changed(standard, colorblind);
            int gold = changed(colorblind, own);
            // The preset's colors are brighter (lapis, coal), so shader packs that darken the scene can show more of them, never fewer.
            check(name + ": outlines with the default colors (" + outlines + " pixels) and with the preset (" + preset + "), none lost",
                    outlines > 1500 && preset > outlines * 0.8D);
            check(name + ": the preset changes the colors (" + recolored + " pixels)", recolored > 500);
            check(name + ": an own gold color changes one ore (" + gold + " pixels)", gold > 80 && gold < recolored);
            vision(false);
        }
        if (everyPack) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
            context.waitTicks(20);
        }
        run("fill -9 " + FLOOR + " 4 9 " + (FLOOR + 5) + " 9 air", "item replace entity @a armor.head with air");
    }

    // ---------- statistics ----------

    private void checkStatistics() {
        // Vein-mined ores were counted in checkVein. Trees: one felled oak counts once.
        run("fill -8 " + FLOOR + " -8 8 " + (FLOOR + 10) + " 8 air", "fill -8 " + (FLOOR - 1) + " -8 8 " + (FLOOR - 1) + " 8 grass_block",
                "place feature minecraft:oak 0 " + FLOOR + " 4", "tp @a 0.5 " + FLOOR + " 0.5 0 0", "item replace entity @a weapon.mainhand with celestium:celestium_axe");
        context.waitTicks(10);
        long trees = statistic(CelestiumStatistics.Stat.TREES_FELLED);
        server.runOnServer(minecraft -> player(minecraft).gameMode.destroyBlock(new BlockPos(0, FLOOR, 4)));
        context.waitTicks(5);
        boolean felled = server.computeOnServer(minecraft -> !minecraft.overworld().getBlockState(new BlockPos(0, FLOOR + 2, 4)).is(Blocks.OAK_LOG));
        check("scene: the oak was felled", felled);
        check("one felled tree counts once", statistic(CelestiumStatistics.Stat.TREES_FELLED) - trees == 1);
        server.runOnServer(minecraft -> player(minecraft).gameMode.destroyBlock(new BlockPos(0, FLOOR - 1, 6)));
        check("breaking a block that is no tree does not count", statistic(CelestiumStatistics.Stat.TREES_FELLED) - trees == 1);

        // Rage: three kills with the sword.
        run("item replace entity @a weapon.mainhand with celestium:celestium_sword");
        long rage = statistic(CelestiumStatistics.Stat.RAGE_GAINED);
        for (int kill = 0; kill < 3; kill++) {
            run("summon cow 0.5 " + FLOOR + " 2.5 {NoAI:1b,Health:1f}");
            context.waitTicks(2);
            server.runOnServer(minecraft -> {
                ServerPlayer player = player(minecraft);
                player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4), entity -> entity != player && entity.isAlive()).forEach(player::attack);
            });
            context.waitTicks(2);
        }
        check("three sword kills add three rage (" + (statistic(CelestiumStatistics.Stat.RAGE_GAINED) - rage) + ")", statistic(CelestiumStatistics.Stat.RAGE_GAINED) - rage == 3);
        run("kill @e[type=!player]");

        // Growth: a wheat field with the hoe in hand, then without.
        run("fill -6 " + (FLOOR - 1) + " -6 -2 " + (FLOOR - 1) + " -2 farmland", "fill -6 " + FLOOR + " -6 -2 " + FLOOR + " -2 wheat[age=0]",
                "item replace entity @a weapon.mainhand with celestium:celestium_hoe", "gamerule random_tick_speed 40");
        long grown = statistic(CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED);
        context.waitTicks(40);
        long boosted = statistic(CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED) - grown;
        int stages = server.computeOnServer(minecraft -> {
            int sum = 0;
            for (BlockPos pos : BlockPos.betweenClosed(-6, FLOOR, -6, -2, FLOOR, -2)) {
                if (minecraft.overworld().getBlockState(pos).getBlock() instanceof CropBlock crop) {
                    sum += crop.getAge(minecraft.overworld().getBlockState(pos));
                }
            }
            return sum;
        });
        check("the aura's growth steps are counted (" + boosted + " of " + stages + " steps)", boosted > 0 && boosted <= stages);
        run("item replace entity @a weapon.mainhand with stone", "fill -6 " + FLOOR + " -6 -2 " + FLOOR + " -2 wheat[age=0]");
        context.waitTicks(5);
        long withoutHoe = statistic(CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED);
        context.waitTicks(40);
        check("no hoe in hand, nothing counted", statistic(CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED) == withoutHoe);
        run("gamerule random_tick_speed 0", "fill -6 " + (FLOOR - 1) + " -6 -2 " + FLOOR + " -2 air", "fill -6 " + (FLOOR - 1) + " -6 -2 " + (FLOOR - 1) + " -2 grass_block");

        checkStatisticsScreen();
    }

    private void checkStatisticsSaved() {
        check("the numbers came back with the world: " + statistics(), statistic(CelestiumStatistics.Stat.ORES_VEIN_MINED) == 10
                && statistic(CelestiumStatistics.Stat.TREES_FELLED) == 1 && statistic(CelestiumStatistics.Stat.RAGE_GAINED) == 3
                && statistic(CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED) > 0);
        checkStatisticsScreen();
    }

    /** Minecraft's own screen: five Celestium rows in the General tab, sorted in by name, with the server's numbers. */
    private void checkStatisticsScreen() {
        context.runOnClient(client -> GameVersion.setScreen(client, new StatsScreen(null, client.player.getStats())));
        context.waitTicks(40);
        Map<String, Integer> numbers = statistics();
        List<String> rows = context.computeOnClient(client -> {
            AbstractSelectionList<?> list = (AbstractSelectionList<?>) find(GameVersion.screen(client), child -> child instanceof AbstractSelectionList<?> selection
                    && selection.children().stream().anyMatch(CelestiumStatEntry.class::isInstance));
            return list == null ? List.<String>of() : list.children().stream().map(row -> row instanceof CelestiumStatEntry entry
                    ? "*" + entry.name().getString() : ((net.inklinggamer.celestium.mixin.client.StatsGeneralEntryAccessor) row).celestium$statDisplay().getString()).toList();
        });
        List<String> own = rows.stream().filter(row -> row.startsWith("*")).toList();
        check("the General tab has the five Celestium rows: " + own, own.size() == 5 && own.contains("*Ores Vein-Mined") && own.contains("*Trees Felled")
                && own.contains("*Structures Found with Ground Slam") && own.contains("*Crop Growth Boosted") && own.contains("*Rage Gained"));
        List<String> names = rows.stream().map(row -> row.replace("*", "")).toList();
        check("sorted in with Minecraft's rows by name", names.equals(names.stream().sorted().toList()) && names.size() > 30);
        boolean same = context.computeOnClient(client -> numbers.entrySet().stream().allMatch(entry ->
                CelestiumStatisticsClient.count(CelestiumStatistics.Stat.valueOf(entry.getKey().toUpperCase(java.util.Locale.ROOT))) == entry.getValue()));
        check("the rows show the server's numbers " + numbers, same && !numbers.isEmpty());
        GameVersion.takeScreenshot(context, "customization-statistics-" + scene.replace(' ', '-'));
        context.runOnClient(client -> GameVersion.setScreen(client, null));
    }

    // ---------- slam and data pack tags ----------

    private void checkSlamStatistic() {
        long found = statistic(CelestiumStatistics.Stat.STRUCTURES_FOUND);
        Identifier target = slamAt(200);
        check("the default slam above Y 0 finds a Trial Chamber (" + target + ")", Identifier.withDefaultNamespace("trial_chambers").equals(target));
        check("a found structure counts once", statistic(CelestiumStatistics.Stat.STRUCTURES_FOUND) - found == 1);
    }

    private void checkTags() {
        writeDataPack();
        run("reload");
        context.waitTicks(40);
        check("scene: the test data pack is on", server.computeOnServer(minecraft -> minecraft.getPackRepository().getSelectedIds().contains("file/celestium_p11")));

        // Shovel: snow blocks dig in 3x3, but give no bonus drops.
        check("snow blocks dig in 3x3 now, without bonus drops", server.computeOnServer(minecraft ->
                CelestiumShovelHelper.isAreaMineable(Blocks.SNOW_BLOCK.defaultBlockState()) && !CelestiumShovelHelper.isLooseEarthBlock(Blocks.SNOW_BLOCK.defaultBlockState())
                        && CelestiumShovelHelper.isLooseEarthBlock(Blocks.DIRT.defaultBlockState())));
        room(200);
        run("fill -3 201 4 3 205 4 snow_block", "item replace entity @a weapon.mainhand with celestium:celestium_shovel[custom_data={AreaMiningEnabled:1b}]");
        look(0.5D, 202.5D, 4.0D);
        context.waitTicks(10);
        breakBlock(new BlockPos(0, 202, 4), true);
        int snow = server.computeOnServer(minecraft -> {
            int air = 0;
            for (BlockPos pos : BlockPos.betweenClosed(-1, 201, 4, 1, 203, 4)) {
                air += minecraft.overworld().getBlockState(pos).isAir() ? 1 : 0;
            }
            return air;
        });
        check("the shovel digs 3x3 in snow blocks (" + snow + " of 9)", snow == 9);

        // Hoe: the pack replaced the list with carrots and sugar cane.
        room(200);
        run("fill -4 200 2 4 200 6 farmland", "fill -4 201 2 -2 201 4 wheat[age=7]", "fill 2 201 2 4 201 4 carrots[age=7]",
                "item replace entity @a weapon.mainhand with celestium:celestium_hoe");
        context.waitTicks(5);
        boolean wheat = server.computeOnServer(minecraft -> CelestiumHoeManager.harvestAndReplant(minecraft.overworld(), player(minecraft), InteractionHand.MAIN_HAND, new BlockPos(-3, 201, 3)));
        boolean carrots = server.computeOnServer(minecraft -> CelestiumHoeManager.harvestAndReplant(minecraft.overworld(), player(minecraft), InteractionHand.MAIN_HAND, new BlockPos(3, 201, 3)));
        check("wheat is no hoe crop now, carrots still are", !wheat && carrots);
        check("sugar cane gets the aura, wheat no longer", server.computeOnServer(minecraft ->
                CelestiumHoeHelper.isGrowthBoostedCrop(Blocks.SUGAR_CANE.defaultBlockState()) && !CelestiumHoeHelper.isGrowthBoostedCrop(Blocks.WHEAT.defaultBlockState())));

        // Axe: bone blocks with a moss crown are a tree.
        room(200);
        run("fill 0 201 4 0 204 4 bone_block", "fill -1 205 3 1 205 5 moss_block", "fill -1 204 3 1 204 3 moss_block",
                "fill 3 201 4 3 204 4 stone", "item replace entity @a weapon.mainhand with celestium:celestium_axe");
        context.waitTicks(5);
        long trees = statistic(CelestiumStatistics.Stat.TREES_FELLED);
        server.runOnServer(minecraft -> player(minecraft).gameMode.destroyBlock(new BlockPos(0, 201, 4)));
        context.waitTicks(5);
        boolean bones = server.computeOnServer(minecraft -> BlockPos.betweenClosedStream(0, 201, 4, 0, 204, 4).allMatch(pos -> minecraft.overworld().getBlockState(pos).isAir()));
        check("a bone block trunk with a moss crown is felled whole", bones && statistic(CelestiumStatistics.Stat.TREES_FELLED) - trees == 1);

        // Slam: the overworld tag now names Plains Villages; below Y 0 the tag is empty.
        Identifier village = Identifier.withDefaultNamespace("village_plains");
        Identifier target = slamAt(200);
        BlockPos marker = markerPos();
        BlockPos expected = server.computeOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            HolderSet<Structure> set = HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, village)));
            var pair = level.getChunkSource().getGenerator().findNearestMapStructure(level, set, new BlockPos(0, 200, 0), 512, false);
            return pair == null ? null : pair.getFirst();
        });
        check("the slam finds the nearest Plains Village (" + marker + ", the game's search: " + expected + ")", village.equals(target) && marker != null && marker.equals(expected));
        if (marker != null) {
            long blocks = Math.round(Math.hypot(marker.getX() + 0.5D, marker.getZ() + 0.5D));
            String label = context.computeOnClient(client -> Component.translatable("hud.celestium.slam_target_distance", CelestiumSlamTarget.displayName(village), blocks).getString());
            check("the label names it from its id: \"" + label + "\"", label.equals("Village Plains · " + blocks + " blocks"));
        }
        CelestiumSlamTarget.Colors colors = CelestiumSlamTarget.colors(village);
        check("it gets its own beam color", colors.beam() != CelestiumSlamTarget.TRIAL_CHAMBER.beamColor() && colors.beam() != CelestiumSlamTarget.ANCIENT_CITY.beamColor());
        long found = statistic(CelestiumStatistics.Stat.STRUCTURES_FOUND);
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.empty()));
        Identifier none = slamAt(-40);
        String message = context.computeOnClient(client -> ((Component) read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "overlayMessageString")).getString());
        check("below Y 0 the empty tag finds nothing: \"" + message + "\"", none == null && message.replaceAll("§.", "").equals("No structure found nearby"));
        check("nothing found counts nothing", statistic(CelestiumStatistics.Stat.STRUCTURES_FOUND) == found);
    }

    private void writeDataPack() {
        Path pack = server.computeOnServer(minecraft -> minecraft.getWorldPath(LevelResource.DATAPACK_DIR)).resolve("celestium_p11");
        try {
            write(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"Celestium phase 11 test\",\"min_format\":90,\"max_format\":200}}");
            Path tags = pack.resolve("data/celestium/tags");
            write(tags.resolve("block/celestium_shovel_area_mineable.json"), "{\"values\":[\"minecraft:snow_block\"]}");
            write(tags.resolve("block/celestium_hoe_supported_crops.json"), "{\"replace\":true,\"values\":[\"minecraft:carrots\",\"minecraft:sugar_cane\"]}");
            write(tags.resolve("block/tree_trunks.json"), "{\"values\":[\"minecraft:bone_block\"]}");
            write(tags.resolve("block/tree_crowns.json"), "{\"values\":[\"minecraft:moss_block\"]}");
            write(tags.resolve("worldgen/structure/slam_targets/minecraft/overworld.json"), "{\"replace\":true,\"values\":[\"minecraft:village_plains\"]}");
            write(tags.resolve("worldgen/structure/slam_targets_below_zero/minecraft/overworld.json"), "{\"replace\":true,\"values\":[]}");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** A real slam in a closed stone room at that height. Returns the structure the client shows, or null. */
    @SuppressWarnings("unchecked")
    private Identifier slamAt(int standY) {
        run("forceload add -4 -4 4 4");
        context.waitTicks(10);
        run("fill -4 " + (standY - 2) + " -4 4 " + (standY + 5) + " 4 stone", "fill -3 " + standY + " -3 3 " + (standY + 4) + " 3 air",
                "tp @a 0.5 " + standY + " 0.5 0 90", "item replace entity @a weapon.mainhand with celestium:celestium_shovel");
        context.waitTicks(30);
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            player.setAttached((AttachmentType<Long>) read(CelestiumShovelManager.class, null, "LAST_SLAM"), player.level().getGameTime() - 100_000L);
        });
        context.runOnClient(client -> CelestiumShovelClient.syncTrialChamberMarker(BlockPos.ZERO, Identifier.withDefaultNamespace("the_end"), 0));
        context.waitTicks(2);
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitTicks(2);
        context.waitFor(client -> client.player.onGround());
        context.waitTicks(10);
        releaseKeys();
        context.waitTicks(5);
        return context.computeOnClient(client -> (Identifier) read(CelestiumShovelClient.class, null, "slamTarget"));
    }

    private BlockPos markerPos() {
        return context.computeOnClient(client -> (BlockPos) read(CelestiumShovelClient.class, null, "slamMarkerPos"));
    }

    // ---------- helpers ----------

    /** A stone room in front of the player: floor, a wall 5 high 4 blocks ahead, air between. */
    private void room() {
        room(FLOOR);
    }

    private void room(int floor) {
        run("fill -6 " + (floor - 1) + " -2 6 " + (floor + 6) + " 8 air", "fill -6 " + (floor - 1) + " -2 6 " + (floor - 1) + " 8 stone",
                "fill -6 " + floor + " 4 6 " + (floor + 4) + " 4 stone", "tp @a 0.5 " + floor + " 0.5 0 0", "clear @a");
        context.waitTicks(5);
    }

    /** Turns the player so the crosshair is on this point. */
    private void look(double x, double y, double z) {
        Vec3 feet = server.computeOnServer(minecraft -> player(minecraft).position());
        Vec3 eye = server.computeOnServer(minecraft -> player(minecraft).getEyePosition());
        double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        run(String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f", feet.x, feet.y, feet.z, yaw, pitch));
        context.waitTicks(3);
    }

    /** Starting to mine stores the 3x3 selection, then the break: the server side of one click. */
    private void breakBlock(BlockPos pos, boolean shovel) {
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            if (shovel) {
                CelestiumShovelManager.beginMiningSelection(player, pos, net.minecraft.core.Direction.NORTH);
            } else {
                net.inklinggamer.celestium.player.CelestiumPickaxeManager.beginMiningSelection(player, pos, net.minecraft.core.Direction.NORTH);
            }
            player.gameMode.destroyBlock(pos);
        });
        context.waitTicks(5);
    }

    private void use() {
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(5);
    }

    private void releaseKeys() {
        context.getInput().releaseKey(options -> options.keyJump);
        context.getInput().releaseKey(options -> options.keyAttack);
        context.getInput().releaseKey(options -> options.keyShift);
        context.getInput().releaseKey(options -> options.keyUp);
    }

    private static void vision(boolean on) {
        try {
            var field = CelestiumXrayController.class.getDeclaredField("xrayEnabledByPlayer");
            field.setAccessible(true);
            field.setBoolean(null, on);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private String counts() {
        return context.computeOnClient(client -> CelestiumOreCounter.rows(CelestiumXrayController.oreCounts()).stream()
                .map(row -> row.type().key() + " " + row.count()).collect(Collectors.joining(", ")));
    }

    private OreColor color(net.minecraft.world.level.block.Block block) {
        return context.computeOnClient(client -> CelestiumOrePalette.getColor(block));
    }

    private static void resetClientOptions() {
        CelestiumClientOptions.resetOreColors();
        CelestiumClientOptions.setOreColorPreset(CelestiumClientOptions.OreColorPreset.DEFAULT);
        CelestiumClientOptions.setVisionRange(0);
    }

    private Screen screen() {
        return context.computeOnClient(client -> GameVersion.screen(client));
    }

    /** Clicks the widget whose text contains this with the real mouse, like a player. */
    private void press(String text) {
        double[] middle = context.computeOnClient(client -> {
            GuiEventListener widget = find(GameVersion.screen(client), child -> child instanceof AbstractWidget w && w.getMessage().getString().contains(text));
            if (!(widget instanceof AbstractWidget button)) {
                return null;
            }
            int scale = client.getWindow().getGuiScale();
            return new double[] {(button.getX() + button.getWidth() / 2.0D) * scale, (button.getY() + button.getHeight() / 2.0D) * scale};
        });
        check("scene: the button \"" + text + "\" is there", middle != null);
        if (middle == null) {
            return;
        }
        context.getInput().setCursorPos(middle[0], middle[1]);
        context.waitTicks(2);
        // The attack key is the left mouse button, which has another number since 26.3.
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(5);
    }

    private static String widgetText(Screen screen, String text) {
        GuiEventListener widget = find(screen, child -> child instanceof AbstractWidget w && w.getMessage().getString().contains(text));
        return widget instanceof AbstractWidget w ? w.getMessage().getString() : "";
    }

    private static GuiEventListener find(ContainerEventHandler parent, java.util.function.Predicate<GuiEventListener> test) {
        if (parent == null) {
            return null;
        }
        for (GuiEventListener child : parent.children()) {
            if (test.test(child)) {
                return child;
            }
            GuiEventListener found = child instanceof ContainerEventHandler container ? find(container, test) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private long statistic(CelestiumStatistics.Stat stat) {
        return server.computeOnServer(minecraft -> CelestiumStatistics.counts(player(minecraft)).getOrDefault(stat.key(), 0));
    }

    private Map<String, Integer> statistics() {
        return server.computeOnServer(minecraft -> Map.copyOf(CelestiumStatistics.counts(player(minecraft))));
    }

    private BufferedImage picture(String name, String shaders) {
        try {
            return ImageIO.read(GameVersion.takeScreenshot(context, "customization-" + name + "-" + shaders.replaceAll("[^A-Za-z0-9]+", "-")).toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels that differ clearly, in the middle band where the ores are. */
    private static int changed(BufferedImage before, BufferedImage after) {
        int count = 0;
        for (int y = (int) (after.getHeight() * 0.2D); y < after.getHeight() * 0.6D; y++) {
            for (int x = (int) (after.getWidth() * 0.05D); x < after.getWidth() * 0.95D; x++) {
                int a = before.getRGB(x, y), b = after.getRGB(x, y);
                count += Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255)) > 60 ? 1 : 0;
            }
        }
        return count;
    }

    private static Vec3 horizontal(Vec3 velocity) {
        return new Vec3(velocity.x, 0.0D, velocity.z);
    }

    private static ServerPlayer player(MinecraftServer minecraft) {
        return minecraft.getPlayerList().getPlayers().getFirst();
    }

    private static void writeConfig(String content) {
        try {
            Files.writeString(CONFIG, content);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static void deleteConfig() {
        try {
            Files.deleteIfExists(CONFIG);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static String text(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void step(String name, Runnable step) {
        try {
            step.run();
        } catch (Throwable error) {
            error.printStackTrace(System.out);
            check(name + " crashed: " + error, false);
            releaseKeys();
            context.runOnClient(client -> GameVersion.setScreen(client, null));
        }
    }

    private static void log(String text) {
        System.out.println("PHASE11 " + text);
    }

    private void check(String name, boolean passed) {
        checks++;
        String line = scene + ": " + name;
        System.out.println("PHASE11 " + (passed ? "PASS " : "FAIL ") + line);
        if (!passed) {
            failures.add(line);
        }
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }
}
