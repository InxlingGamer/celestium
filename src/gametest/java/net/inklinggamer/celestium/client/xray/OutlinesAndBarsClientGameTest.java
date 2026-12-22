package net.inklinggamer.celestium.client.xray;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.CelestiumRageHud;
import net.inklinggamer.celestium.client.CelestiumShovelClient;
import net.inklinggamer.celestium.client.CelestiumSpearStunCooldownHud;
import net.inklinggamer.celestium.client.CelestiumThrustCooldownHud;
import net.inklinggamer.celestium.client.CelestiumVeinPreview;
import net.inklinggamer.celestium.client.LeftHotbarStatusBarLayout;
import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** The vein mining preview, the Trial Chamber beam and the icons on the bars, with shaders off and with every shader pack. */
public final class OutlinesAndBarsClientGameTest implements FabricClientGameTest {
    private static final int FAR = 900;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        context.runOnClient(client -> {
            client.options.renderDistance().set(6);
            client.options.pauseOnLostFocus = false;
        });
        context.getInput().resizeWindow(854, 480);
        if (iris) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
        }

        try (var world = context.worldBuilder().create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "time set 6000", "weather clear", "gamemode survival @a", "effect give @a resistance infinite 4 true",
                    "fill -30 79 -30 30 79 30 stone", "tp @a 0.5 80 0.5 0 0");
            GameVersion.waitForChunksRender(world);
            context.waitTicks(40);

            checkPreviewBlocks();
            checkPictures("shaders off");
            if (iris) {
                for (String pack : VisionOutlineClientGameTest.shaderPacks()) {
                    context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                    context.waitTicks(60);
                    checkPictures(pack);
                }
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
                context.waitTicks(20);
            }
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("Outlines or bars are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    /** The preview must show exactly the blocks that the server breaks. */
    private void checkPreviewBlocks() {
        equip("celestium:celestium_pickaxe");
        compareWithMining("a vein that goes around a corner", 7,
                "setblock 0 81 3 iron_ore", "setblock 0 81 4 deepslate_iron_ore", "setblock 1 82 5 iron_ore", "fill 2 82 5 4 82 5 iron_ore", "setblock 4 83 6 iron_ore",
                "setblock 0 82 3 gold_ore", "setblock 1 81 3 coal_ore");
        compareWithMining("a vein above the limit", 128, "fill -10 80 3 10 90 12 coal_ore");

        scene("setblock 0 81 3 diamond_ore");
        check("a single ore needs no preview", preview().isEmpty());
        scene("fill 0 81 3 3 81 3 stone");
        check("stone has no preview", preview().isEmpty());
        scene("fill 0 81 3 3 81 3 diamond_ore");
        check("a vein has a preview", preview().size() == 4);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(5);
        check("sneaking hides the preview, because it turns vein mining off", preview().isEmpty());
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(8);
        check("the preview returns after sneaking", preview().size() == 4);
        run("setblock 3 81 3 stone");
        context.waitTicks(10);
        check("the preview follows changes in the vein", preview().size() == 3);
        equip("minecraft:netherite_pickaxe");
        check("other pickaxes have no preview", preview().isEmpty());

        equip("celestium:celestium_pickaxe[custom_data={AreaMiningEnabled:true}]");
        String[] twoVeins = {"fill 1 80 3 1 80 6 iron_ore", "fill -1 82 3 -1 82 6 deepslate_gold_ore"};
        scene(twoVeins);
        var colors = context.computeOnClient(client -> Map.copyOf(CelestiumVeinPreview.blocks()));
        check("every ore has its Vision color", CelestiumOrePalette.getColor(Blocks.IRON_ORE).equals(colors.get(new BlockPos(1, 80, 6)))
                && CelestiumOrePalette.getColor(Blocks.GOLD_ORE).equals(colors.get(new BlockPos(-1, 82, 6))));
        compareWithMining("3x3 mode with two veins", 8, twoVeins);
        equip("air");
    }

    private void compareWithMining(String name, int expected, String... commands) {
        scene(commands);
        Set<BlockPos> shown = preview();
        check(name + ": the preview shows " + shown.size() + " of " + expected + " blocks", shown.size() == expected);
        Set<BlockPos> ores = ores();
        context.getInput().holdKey(options -> options.keyAttack);
        for (int waited = 0; waited < 100 && ores().size() == ores.size(); waited++) {
            context.waitTick();
        }
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(3);
        ores.removeAll(ores());
        check(name + ": the server broke " + ores.size() + " blocks, the same ones", ores.equals(shown));
        run("kill @e[type=item]", "kill @e[type=experience_orb]");
    }

    private void scene(String... commands) {
        run("fill -12 80 3 12 91 13 air", "fill -12 80 3 12 91 13 stone", "tp @a 0.5 80 0.5 0 0");
        run(commands);
        context.waitTicks(15);
    }

    private Set<BlockPos> ores() {
        Set<BlockPos> found = new HashSet<>();
        server.runOnServer(minecraft -> {
            ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
            for (BlockPos pos : BlockPos.betweenClosed(-12, 80, 3, 12, 91, 13)) {
                var state = player.level().getBlockState(pos);
                if (!state.isAir() && !state.is(Blocks.STONE)) {
                    found.add(pos.immutable());
                }
            }
        });
        return found;
    }

    private Set<BlockPos> preview() {
        return context.computeOnClient(client -> new HashSet<>(CelestiumVeinPreview.blocks().keySet()));
    }

    private void checkPictures(String shaders) {
        equip("celestium:celestium_pickaxe");
        // Only the first ore is visible. The others are behind stone.
        scene("setblock 0 81 3 diamond_ore", "fill 0 82 4 3 82 4 diamond_ore", "fill 3 83 5 3 84 5 deepslate_diamond_ore", "setblock -1 80 4 diamond_ore");
        BufferedImage with = picture("vein", shaders);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(10);
        BufferedImage without = picture("vein-sneaking", shaders);
        context.getInput().releaseKey(options -> options.keyShift);
        report("vein outline, " + shaders, brighter(without, with), 1200);
        // Not exactly straight ahead: there Sildur's draws every beacon beam nearly black, also the ones of real beacons.
        run("fill -12 80 3 12 91 13 air", "tp @a 0.5 80 0.5 2 -3");

        for (int distance : new int[] {40, FAR}) {
            marker(null, CelestiumSlamTarget.TRIAL_CHAMBER);
            BufferedImage noBeam = picture("no-beam-" + distance, shaders);
            // Every slam target has its own color (phase 10): each must show in the sky.
            for (CelestiumSlamTarget target : CelestiumSlamTarget.values()) {
                marker(new BlockPos(0, -20, distance), target);
                String name = target.name().toLowerCase(java.util.Locale.ROOT);
                report(name + " beam at " + distance + " blocks, " + shaders,
                        toward(noBeam, picture("beam-" + name + "-" + distance, shaders), target.beamColor()), 600);
            }
        }
        marker(null, CelestiumSlamTarget.TRIAL_CHAMBER);
        checkNetherBeam(shaders);

        BufferedImage noBars = picture("no-bars", shaders);
        bars(7);
        BufferedImage bars = picture("bars", shaders);
        bars(0);
        int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
        int width = context.computeOnClient(client -> client.getWindow().getGuiScaledWidth());
        int iconX = width / 2 - 91 - 4 - LeftHotbarStatusBarLayout.DEFAULT_BAR_WIDTH - 10;
        for (int row = 0; row < 2; row++) {
            int changed = 0;
            for (int x = iconX * scale; x < (iconX + 9) * scale; x++) {
                for (int y = bars.getHeight() - (1 + (row + 1) * 9) * scale; y < bars.getHeight() - (1 + row * 9) * scale; y++) {
                    changed += bars.getRGB(x, y) != noBars.getRGB(x, y) ? 1 : 0;
                }
            }
            report((row == 0 ? "rage" : "double jump") + " icon, " + shaders, changed, 20 * scale * scale);
        }
        equip("air");
    }

    /**
     * The Nether Fortress beam in the red fog of the Nether, in a room cleared 40 blocks deep. MakeUp darkens the whole Nether and keeps the
     * beam thin: 281 to 301 pixels where the other packs give 538 to 978, with the beam clearly visible in its picture (phase 10).
     */
    private void checkNetherBeam(String shaders) {
        String in = "execute in minecraft:the_nether run ";
        run(in + "forceload add -16 -16 16 48");
        context.waitTicks(20);
        run(in + "fill -10 99 -4 10 99 45 netherrack", in + "fill -10 100 -4 10 122 45 air", in + "tp @a 0.5 100 0.5 2 -3");
        context.waitTicks(40);
        BufferedImage noBeam = picture("nether-no-beam", shaders);
        context.runOnClient(client -> CelestiumShovelClient.syncSlamTarget(new BlockPos(0, 64, 40), Identifier.withDefaultNamespace("the_nether"), 1200,
                CelestiumSlamTarget.NETHER_FORTRESS));
        context.waitTicks(10);
        report("nether_fortress beam in the Nether at 40 blocks, " + shaders,
                toward(noBeam, picture("nether-beam-40", shaders), CelestiumSlamTarget.NETHER_FORTRESS.beamColor()), 200);
        context.runOnClient(client -> CelestiumShovelClient.syncSlamTarget(BlockPos.ZERO, Identifier.withDefaultNamespace("the_nether"), 0,
                CelestiumSlamTarget.NETHER_FORTRESS));
        run("execute in minecraft:overworld run tp @a 0.5 80 0.5 2 -3");
        context.waitTicks(40);
    }

    private void bars(int rage) {
        equip(rage > 0 ? "celestium:celestium_sword" : "celestium:celestium_pickaxe");
        context.runOnClient(client -> {
            CelestiumRageHud.syncStacks(rage);
            CelestiumThrustCooldownHud.syncCooldown(rage > 0 ? 400 : 0);
            CelestiumSpearStunCooldownHud.syncCooldown(0);
        });
        context.waitTicks(10);
    }

    private void marker(BlockPos pos, CelestiumSlamTarget target) {
        context.runOnClient(client -> CelestiumShovelClient.syncSlamTarget(
                pos == null ? BlockPos.ZERO : pos, Identifier.withDefaultNamespace("overworld"), pos == null ? 0 : 1200, target));
        context.waitTicks(10);
    }

    private void equip(String item) {
        run("item replace entity @a weapon.mainhand with " + item);
        context.waitTicks(15);
    }

    private BufferedImage picture(String name, String shaders) {
        Path file = GameVersion.takeScreenshot(context, name + "-" + shaders.replaceAll("[^A-Za-z0-9]+", "-"));
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels that the outline made brighter. Not its color: Photon tints all lines yellow on 26.3 and 26.4. */
    private static int brighter(BufferedImage before, BufferedImage after) {
        int count = 0;
        for (int y = 0; y < after.getHeight() * 0.7D; y++) {
            for (int x = after.getWidth() / 20; x < after.getWidth() * 0.75D; x++) {
                count += (after.getRGB(x, y) >> 8 & 255) - (before.getRGB(x, y) >> 8 & 255) > 30 ? 1 : 0;
            }
        }
        return count;
    }

    /** Pixels that moved toward the hue of {@code beamColor} (away from grey) by more than 30, in the sky above the label. */
    private static int toward(BufferedImage before, BufferedImage after, int beamColor) {
        double[] direction = hue(beamColor);
        int count = 0;
        for (int y = after.getHeight() / 20; y < after.getHeight() * 0.35D; y++) {
            for (int x = (int) (after.getWidth() * 0.4D); x < after.getWidth() * 0.6D; x++) {
                int a = after.getRGB(x, y);
                int b = before.getRGB(x, y);
                double moved = ((a >> 16 & 255) - (b >> 16 & 255)) * direction[0] + ((a >> 8 & 255) - (b >> 8 & 255)) * direction[1]
                        + ((a & 255) - (b & 255)) * direction[2];
                count += moved > 30.0D ? 1 : 0;
            }
        }
        return count;
    }

    private static double[] hue(int color) {
        double r = color >> 16 & 255;
        double g = color >> 8 & 255;
        double b = color & 255;
        double mean = (r + g + b) / 3.0D;
        double length = Math.sqrt((r - mean) * (r - mean) + (g - mean) * (g - mean) + (b - mean) * (b - mean));
        return new double[] {(r - mean) / length, (g - mean) / length, (b - mean) / length};
    }

    private void report(String name, int pixels, int minimum) {
        check(name + ": " + pixels + " pixels, at least " + minimum + " needed", pixels >= minimum);
    }

    private void check(String name, boolean passed) {
        System.out.println("OUTLINES " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) {
            failures.add(name);
        }
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }
}
