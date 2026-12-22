package net.inklinggamer.celestium.client.xray;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.inklinggamer.celestium.client.CelestiumOreCounter;
import net.inklinggamer.celestium.client.CelestiumSettingsScreen;
import net.inklinggamer.celestium.client.CelestiumSlamCooldownHud;
import net.inklinggamer.celestium.client.CelestiumVeinPreview;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.block.Blocks;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Phase 8 of 1.3: the slam cooldown bar, the mode badge, the vein size, the Vision ore counter, the Celestium settings
 * screen, its button in the ore filter, and Mod Menu (with -PmodMenuJar). With Iris: the HUD with every shader pack.
 */
public final class HudAndSettingsClientGameTest implements FabricClientGameTest {
    private static final Path SERVER_FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-server.properties");
    private static final Path CLIENT_FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties");
    private static final int SCALE = 2;
    private static final int GUI_WIDTH = 427;
    private static final int GUI_HEIGHT = 240;
    private static final int GRID_ON = 0x55FF55;
    private static final int GRID_OFF = 0x9A9A9A;
    private static final int FORTUNE = 0xFFC94A;
    private static final int SILK_TOUCH = 0x8FE3FF;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private int checks;
    private int shots;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(6);
            client.options.guiScale().set(SCALE);
            // Drifting clouds would change the pictures that are compared.
            client.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        });
        context.getInput().resizeWindow(854, 480);
        if (iris) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
        }
        try {
            Files.deleteIfExists(SERVER_FILE);
            defaults();
            TestWorldSave save;
            try (var world = context.worldBuilder().create()) {
                server = world.getServer();
                save = world.getWorldSave();
                run("gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "weather clear", "time set 6000",
                        "gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 4 true",
                        "fill -16 79 -16 16 79 16 stone", "fill -16 80 -16 16 100 16 air", "tp @a 0.5 80 0.5 0 0");
                GameVersion.waitForChunksRender(world);
                context.waitTicks(40);
                badge();
                veinSize();
                slamBar();
                oreCounter();
                screens();
                if (iris) {
                    shaders();
                }
                slamBeforeRelog();
            }
            try (var world = save.open()) {
                server = world.getServer();
                context.waitTicks(40);
                slamAfterRelog();
            }
            Files.writeString(SERVER_FILE, "groundSlamCooldown=0\n");
            try (var world = save.open()) {
                server = world.getServer();
                context.waitTicks(40);
                slamWithoutCooldown();
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        } finally {
            System.out.println("HUD AND SETTINGS " + checks + " checks, " + (checks - failures.size()) + " passed, " + failures.size() + " failed");
            defaults();
            try {
                Files.deleteIfExists(SERVER_FILE);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("HUD or settings are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    // ---- Mode badge ----

    private void badge() {
        run("tp @p 0.5 80 0.5 0 0");
        equip("air");
        BufferedImage base = picture("badge-base");
        equip("celestium:celestium_pickaxe");
        BufferedImage fortune = picture("badge-pickaxe");
        int[] badge = {GUI_WIDTH / 2 + 91, GUI_HEIGHT - 22, GUI_WIDTH / 2 + 91 + 70, GUI_HEIGHT};
        check("pickaxe: grey 3x3 grid (" + count(fortune, base, badge, GRID_OFF) + " pixels)", count(fortune, base, badge, GRID_OFF) >= 100);
        check("pickaxe: Fortune in gold", count(fortune, base, badge, FORTUNE) >= 40 && count(fortune, base, badge, SILK_TOUCH) == 0);
        check("pickaxe: no green grid while 3x3 is off", count(fortune, base, badge, GRID_ON) == 0);

        equip("celestium:celestium_pickaxe[custom_data={AreaMiningEnabled:1b,SilkModeEnabled:1b}]");
        BufferedImage silk = picture("badge-pickaxe-silk-area");
        check("pickaxe with 3x3: green grid", count(silk, base, badge, GRID_ON) >= 100 && count(silk, base, badge, GRID_OFF) == 0);
        check("pickaxe with Silk Touch: Silk Touch in light blue", count(silk, base, badge, SILK_TOUCH) >= 40 && count(silk, base, badge, FORTUNE) == 0);

        equip("celestium:celestium_shovel[custom_data={AreaMiningEnabled:1b}]");
        BufferedImage shovel = picture("badge-shovel");
        check("shovel with 3x3: green grid without an enchantment", count(shovel, base, badge, GRID_ON) >= 100
                && count(shovel, base, badge, FORTUNE) + count(shovel, base, badge, SILK_TOUCH) == 0);

        equip("celestium:celestium_pickaxe[damage=4063]");
        check("a dormant pickaxe has no badge", badgePixels(picture("badge-dormant"), badge) == 0);
        equip("netherite_pickaxe");
        check("a netherite pickaxe has no badge", badgePixels(picture("badge-netherite"), badge) == 0);

        equip("celestium:celestium_pickaxe");
        context.runOnClient(client -> CelestiumClientOptions.setModeBadge(false));
        check("the badge can be switched off", badgePixels(picture("badge-off"), badge) == 0 && saved().contains("modeBadge=false"));
        context.runOnClient(client -> CelestiumClientOptions.setModeBadge(true));

        // Left-handed with something in the offhand: the offhand slot stands right of the hotbar, the badge moves past it.
        run("item replace entity @p weapon.offhand with torch");
        context.runOnClient(client -> { client.options.mainHand().set(HumanoidArm.LEFT); client.player.setMainArm(HumanoidArm.LEFT); });
        BufferedImage moved = picture("badge-left-handed");
        int[] after = {badge[0] + 29, badge[1], badge[2] + 29, badge[3]};
        int[] slot = {badge[0], badge[1], badge[0] + 29, badge[3]};
        check("left-handed with an offhand item: the badge moves past the offhand slot",
                exact(moved, after, GRID_OFF) >= 100 && exact(moved, slot, GRID_OFF) <= 10);
        context.runOnClient(client -> { client.options.mainHand().set(HumanoidArm.RIGHT); client.player.setMainArm(HumanoidArm.RIGHT); });
        run("item replace entity @p weapon.offhand with air");
        context.runOnClient(client -> client.options.attackIndicator().set(AttackIndicatorStatus.HOTBAR));
        BufferedImage indicator = picture("badge-attack-indicator");
        int[] past = {badge[0] + 24, badge[1], badge[2] + 24, badge[3]};
        check("with the attack indicator next to the hotbar: the badge moves past it",
                exact(indicator, past, GRID_OFF) >= 100 && exact(indicator, new int[] {badge[0], badge[1], badge[0] + 24, badge[3]}, GRID_OFF) <= 10);
        context.runOnClient(client -> client.options.attackIndicator().set(AttackIndicatorStatus.CROSSHAIR));
        run("gamemode spectator @p");
        context.waitTicks(5);
        check("no badge in spectator mode", badgePixels(picture("badge-spectator"), badge) == 0);
        run("gamemode survival @p");
        equip("air");
    }

    // ---- Vein size ----

    private void veinSize() {
        run("fill -1 80 3 1 82 3 stone", "fill -1 80 3 0 81 3 gold_ore", "setblock 1 80 3 gold_ore", "setblock 1 82 3 gold_ore", "setblock -1 82 3 gold_ore",
                "tp @p 0.5 80 0.5 0 15");
        // 7 gold ores, all touching: the vein. The camera looks at the lower middle block.
        equip("celestium:celestium_pickaxe");
        context.waitTicks(10);
        int found = context.computeOnClient(client -> CelestiumVeinPreview.blocks().size());
        check("scene: the preview shows the vein (" + found + " blocks)", found == 7);
        OreColor gold = context.computeOnClient(client -> CelestiumOrePalette.getColor(Blocks.GOLD_ORE));
        int color = gold.red() << 16 | gold.green() << 8 | gold.blue();
        int[] label = {GUI_WIDTH / 2 - 12, GUI_HEIGHT / 2 + 8, GUI_WIDTH / 2 + 12, GUI_HEIGHT / 2 + 21};
        context.runOnClient(client -> CelestiumClientOptions.setVeinSize(false));
        BufferedImage off = picture("vein-off");
        context.runOnClient(client -> CelestiumClientOptions.setVeinSize(true));
        BufferedImage on = picture("vein-on");
        check("the number below the crosshair, in the exact Vision color of gold (" + count(on, off, label, color) + " pixels)", count(on, off, label, color) >= 20);
        check("only the number: the label is narrow (" + width(on, off, label) + " pixels)", width(on, off, label) > 0 && width(on, off, label) <= 6 * SCALE);
        check("the switch is saved", saved().contains("veinSize=true"));
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(10);
        check("no number while sneaking", exact(picture("vein-sneaking"), label, color) == 0);
        context.getInput().releaseKey(options -> options.keyShift);
        run("fill -1 80 3 1 82 3 stone", "setblock 0 81 3 gold_ore");
        context.waitTicks(10);
        check("no number for a single ore", exact(picture("vein-single"), label, color) == 0);
        run("fill -1 80 3 1 82 3 air");
        equip("air");
    }

    // ---- Slam bar ----

    private void slamBar() {
        run("fill -2 79 -2 2 79 2 dirt", "tp @p 0.5 80 0.5 0 90");
        equip("celestium:celestium_shovel");
        context.waitTicks(10);
        BufferedImage base = picture("slam-base");
        check("no bar before the first slam", context.computeOnClient(client -> CelestiumSlamCooldownHud.remainingTicks()) == 0);
        slam();
        int client = context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks());
        int real = server.computeOnServer(mc -> CelestiumShovelManager.getSlamCooldown(player(mc)));
        check("after a slam the client knows the cooldown (" + client + " ticks, server " + real + ")", client > 540 && Math.abs(client - real) <= 3);
        BufferedImage bar = picture("slam-bar");
        int[] row = {GUI_WIDTH / 2 - 91 - 4 - 74 - 10, GUI_HEIGHT - 9, GUI_WIDTH / 2 - 91 - 4, GUI_HEIGHT - 1};
        check("the bar and its icon show left of the hotbar (" + changed(bar, base, row) + " pixels)", changed(bar, base, row) >= 150);
        check("the bar is yellow", yellow(bar, base, row) >= 100);
        context.waitTicks(100);
        int later = context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks());
        check("the bar counts down with the game (" + client + " to " + later + ")", client - later >= 95 && client - later <= 125);
        equip("celestium:celestium_pickaxe");
        check("no slam bar with the pickaxe in hand", yellow(picture("slam-pickaxe"), base, row) == 0);
        equip("celestium:celestium_shovel[damage=4063]");
        check("no slam bar with a dormant shovel", yellow(picture("slam-dormant"), base, row) == 0);
        equip("celestium:celestium_shovel");
        int before = context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks());
        context.runOnClient(c -> CelestiumSlamCooldownHud.syncCooldown(0));
        slam();
        int resynced = context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks());
        check("a slam that is too early sends the time again (" + resynced + " ticks, before " + before + ")", resynced > 0 && resynced <= before);
        run("fill -2 79 -2 2 79 2 stone");
        equip("air");
    }

    private int slamLeftBeforeRelog;

    private void slamBeforeRelog() {
        run("fill -2 79 -2 2 79 2 dirt", "tp @p 0.5 80 0.5 0 90");
        equip("celestium:celestium_shovel");
        setLastSlam(0);
        context.waitTicks(5);
        slamLeftBeforeRelog = server.computeOnServer(mc -> CelestiumShovelManager.getSlamCooldown(player(mc)));
    }

    private void slamAfterRelog() {
        int client = context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks());
        int real = server.computeOnServer(mc -> CelestiumShovelManager.getSlamCooldown(player(mc)));
        check("after opening the world again the bar goes on (" + client + " ticks, server " + real + ", before " + slamLeftBeforeRelog + ")",
                client > 0 && Math.abs(client - real) <= 3 && real <= slamLeftBeforeRelog);
    }

    private void slamWithoutCooldown() {
        run("tp @p 0.5 80 0.5 0 90");
        setLastSlam(100000);
        equip("celestium:celestium_shovel");
        context.runOnClient(c -> CelestiumSlamCooldownHud.syncCooldown(0));
        context.waitTicks(5);
        slam();
        check("with groundSlamCooldown=0 there is no bar after a slam", context.computeOnClient(c -> CelestiumSlamCooldownHud.remainingTicks()) == 0);
        equip("air");
    }

    @SuppressWarnings("unchecked")
    private void setLastSlam(long ticksAgo) {
        server.runOnServer(mc -> {
            ServerPlayer player = player(mc);
            player.setAttached((net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long>) field(CelestiumShovelManager.class, "LAST_SLAM"), mc.overworld().getGameTime() - ticksAgo);
        });
    }

    private void slam() {
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().holdKeyFor(options -> options.keyAttack, 2);
        context.waitFor(client -> client.player.onGround());
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(10);
    }

    // ---- Ore counter ----

    private void oreCounter() {
        check("short numbers: 999, 1k, 1.2k, 12k", CelestiumOreCounter.shortCount(999).equals("999") && CelestiumOreCounter.shortCount(1000).equals("1k")
                && CelestiumOreCounter.shortCount(1234).equals("1.2k") && CelestiumOreCounter.shortCount(12345).equals("12k"));
        // High above the flat world: only the ores placed here are in range.
        run("fill -3 149 -3 3 149 3 glass", "tp @p 0.5 150 0.5 0 0",
                "setblock 5 152 5 coal_ore", "setblock -5 152 5 coal_ore",
                "fill 4 155 -4 4 155 0 gold_ore",
                "setblock -6 151 -6 diamond_ore", "setblock -6 152 -6 diamond_ore", "setblock 8 160 -8 diamond_ore",
                "setblock 30 150 0 emerald_ore",
                "item replace entity @p armor.head with celestium:celestium_helmet");
        equip("air");
        context.waitTicks(40);
        press("key.keyboard.x");
        context.waitTicks(10);
        check("scene: Vision is on", context.computeOnClient(client -> CelestiumXrayController.isVisionOn()));
        check("counts from the Vision cache: coal 2, gold 5, diamond 3, nothing out of range: " + counts(), counts().equals("coal 2, gold 5, diamond 3"));
        run("setblock 0 158 6 diamond_ore");
        context.waitTicks(5);
        check("a new ore is counted at once: " + counts(), counts().equals("coal 2, gold 5, diamond 4"));
        context.runOnClient(client -> CelestiumClientOptions.setOresHidden(List.of("gold"), true));
        context.waitTicks(5);
        check("a type hidden in the ore filter is not counted: " + counts(), counts().equals("coal 2, diamond 4"));
        context.runOnClient(client -> CelestiumClientOptions.setOresHidden(List.of("gold"), false));
        context.waitTicks(5);

        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(false));
        BufferedImage off = picture("counter-off");
        check("the counter switch is saved", saved().contains("oreCounter=false"));
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(true));
        int third = GUI_WIDTH / 3;
        int[] all = {0, 0, GUI_WIDTH, GUI_HEIGHT};
        for (CelestiumOreCounter.Layout layout : CelestiumOreCounter.Layout.values()) {
            for (CelestiumOreCounter.Position position : CelestiumOreCounter.Position.values()) {
                context.runOnClient(client -> {
                    CelestiumClientOptions.setOreCounterLayout(layout);
                    CelestiumClientOptions.setOreCounterPosition(position);
                });
                BufferedImage on = picture("counter-" + layout + "-" + position);
                int[] box = bounds(on, off, all);
                String name = layout + " " + position + " (" + (box == null ? "nothing" : box[0] + "," + box[1] + " to " + box[2] + "," + box[3]) + ")";
                boolean right = position == CelestiumOreCounter.Position.TOP_RIGHT || position == CelestiumOreCounter.Position.RIGHT;
                boolean top = position == CelestiumOreCounter.Position.TOP_LEFT || position == CelestiumOreCounter.Position.TOP_RIGHT;
                int across = layout == CelestiumOreCounter.Layout.ROW ? 3 * 20 : 20;
                int down = layout == CelestiumOreCounter.Layout.ROW ? 20 : 3 * 17;
                check("ore counter " + name, box != null
                        && (right ? box[0] >= GUI_WIDTH - 4 - across - 30 && box[2] <= GUI_WIDTH : box[0] >= 2 && box[2] <= 4 + across + 30)
                        && (top ? box[1] >= 2 && box[1] <= 8 : Math.abs((box[1] + box[3]) / 2 - GUI_HEIGHT / 2) <= 12)
                        && box[3] - box[1] <= down + 4);
                check("saved: " + layout + " " + position, saved().contains("oreCounterLayout=" + layout.name().toLowerCase()) && saved().contains("oreCounterPosition=" + position.name().toLowerCase()));
            }
        }
        context.runOnClient(client -> {
            CelestiumClientOptions.setOreCounterLayout(CelestiumOreCounter.Layout.ROW);
            CelestiumClientOptions.setOreCounterPosition(CelestiumOreCounter.Position.TOP_RIGHT);
        });
        BufferedImage noEffect = picture("counter-top-right");
        run("effect give @p speed 600 0");
        // Speed widens the view over several ticks: both pictures must show the same view.
        context.waitTicks(40);
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(false));
        BufferedImage effectOnly = picture("counter-effect-only");
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(true));
        BufferedImage withEffect = picture("counter-top-right-effect");
        // The effect icon itself can change between two pictures (26.4 animates it, and its size differs between versions):
        // measure only the columns left of it, where the first ore pictures of the row stand.
        int[] leftOfIcon = {GUI_WIDTH - 70, 0, GUI_WIDTH - 30, GUI_HEIGHT};
        int[] a = bounds(noEffect, off, leftOfIcon);
        int[] b = bounds(withEffect, effectOnly, leftOfIcon);
        check("top right: the counter moves below the effect icons (top " + (a == null ? -1 : a[1]) + " to " + (b == null ? -1 : b[1]) + ")",
                a != null && b != null && b[1] - a[1] == 26 && context.computeOnClient(client -> CelestiumOreCounter.effectRows(client.player)) == 1);
        run("effect clear @p speed");
        // And narrows it again over several ticks: the F3 pictures below must show the same view.
        context.waitTicks(40);
        context.runOnClient(client -> CelestiumClientOptions.setOreCounterPosition(CelestiumOreCounter.Position.TOP_LEFT));
        BufferedImage topLeft = picture("counter-top-left");
        int[] corner = {0, 0, third, GUI_HEIGHT / 3};
        check("the diamond picture of the counter is light blue (" + cyan(topLeft, corner) + " pixels, " + cyan(off, corner) + " without the counter)", cyan(topLeft, corner) >= cyan(off, corner) + 10);
        // F3: the numbers on its left change every frame, its right side below the first lines does not. So the counter
        // goes to the right middle, and two F3 pictures with the counter on and off are compared there.
        int[] rightMiddle = {GUI_WIDTH * 2 / 3, GUI_HEIGHT / 2 - 15, GUI_WIDTH, GUI_HEIGHT / 2 + 15};
        context.runOnClient(client -> {
            CelestiumClientOptions.setOreCounterPosition(CelestiumOreCounter.Position.RIGHT);
        });
        BufferedImage rightOn = picture("counter-right-without-f3");
        context.runOnClient(client -> client.debugEntries.setOverlayVisible(true));
        BufferedImage debugOn = picture("counter-f3");
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(false));
        BufferedImage debugOff = picture("counter-f3-switch-off");
        context.runOnClient(client -> {
            client.debugEntries.setOverlayVisible(false);
            CelestiumClientOptions.setOreCounter(true);
            CelestiumClientOptions.setOreCounterPosition(CelestiumOreCounter.Position.TOP_LEFT);
        });
        // A few pixels of the outlines at the edge flicker; the counter itself changes hundreds.
        int shown = changed(rightOn, off, rightMiddle);
        int underF3 = changed(debugOn, debugOff, rightMiddle);
        check("hidden while the F3 screen is open (" + underF3 + " changed pixels, the counter without F3 " + shown + ")", shown >= 200 && underF3 <= 40);
        press("key.keyboard.x");
        context.waitTicks(10);
        BufferedImage visionGone = picture("counter-vision-turned-off");
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(false));
        BufferedImage visionGoneOff = picture("counter-vision-turned-off-switch-off");
        context.runOnClient(client -> CelestiumClientOptions.setOreCounter(true));
        check("no counter while Vision is off", changed(visionGone, visionGoneOff, all) == 0);
        run("fill -8 149 -8 30 160 8 air", "item replace entity @p armor.head with air", "tp @p 0.5 80 0.5 0 0");
        context.waitTicks(10);
    }

    private String counts() {
        return context.computeOnClient(client -> CelestiumOreCounter.rows(CelestiumXrayController.oreCounts()).stream()
                .map(row -> row.type().key() + " " + row.count()).collect(Collectors.joining(", ")));
    }

    // ---- Screens and Mod Menu ----

    private void screens() {
        context.runOnClient(client -> GameVersion.setScreen(client, new CelestiumSettingsScreen(null)));
        context.waitTicks(5);
        click("Tool Modes");
        check("settings: Tool Modes switches off and is saved", !CelestiumClientOptions.isModeBadgeEnabled() && saved().contains("modeBadge=false"));
        click("Tool Modes");
        click("Vein and Tree Size");
        check("settings: Vein Size switches off and is saved", !CelestiumClientOptions.isVeinSizeEnabled() && saved().contains("veinSize=false"));
        click("Vein and Tree Size");
        click("Vision Ore Counter");
        check("settings: Vision Ore Counter switches off and is saved", !CelestiumClientOptions.isOreCounterEnabled() && saved().contains("oreCounter=false"));
        click("Vision Ore Counter");
        click("Celestium Glow");
        check("settings: Celestium Glow switches off and is saved", !CelestiumClientOptions.isArmorGlowEnabled() && saved().contains("armorGlow=false"));
        click("Celestium Glow");
        click("Ore Counter:");
        check("settings: Ore Counter goes to Column", CelestiumClientOptions.oreCounterLayout() == CelestiumOreCounter.Layout.COLUMN && saved().contains("oreCounterLayout=column"));
        click("Ore Counter:");
        List<String> places = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            click("Ore Counter Place");
            places.add(CelestiumClientOptions.oreCounterPosition().name());
        }
        check("settings: Ore Counter Place goes through all four places: " + places, places.equals(List.of("TOP_RIGHT", "LEFT", "RIGHT", "TOP_LEFT")));
        check("settings: everything is back on", CelestiumClientOptions.isModeBadgeEnabled() && CelestiumClientOptions.isVeinSizeEnabled()
                && CelestiumClientOptions.isOreCounterEnabled() && CelestiumClientOptions.isArmorGlowEnabled());
        check("the settings screen has no Vein Size or other switch twice", buttons().stream().filter(text -> text.startsWith("Vein and Tree Size")).count() == 1);
        click("Vision Ore Filter");
        Screen filter = context.computeOnClient(GameVersion::screen);
        check("settings: the ore filter opens", filter instanceof CelestiumOreFilterScreen);
        check("the ore filter opened from the settings has no settings button (no endless stack)", !buttons().contains("Celestium Settings..."));
        check("the ore filter has the ore counter switch", buttons().stream().anyMatch(text -> text.startsWith("Vision Ore Counter")));
        check("the ore filter has no Vein Size switch (user: only in the settings)", buttons().stream().noneMatch(text -> text.startsWith("Vein and Tree Size")));

        context.runOnClient(client -> GameVersion.setScreen(client, null));
        context.waitTicks(3);
        press("key.keyboard.z");
        check("Z opens the ore filter with a settings button", context.computeOnClient(GameVersion::screen) instanceof CelestiumOreFilterScreen && buttons().contains("Celestium Settings..."));
        click("Vision Ore Counter");
        check("Z screen: the ore counter switch works", !CelestiumClientOptions.isOreCounterEnabled());
        click("Vision Ore Counter");
        click("Celestium Settings...");
        check("Z screen: the button opens the Celestium settings", context.computeOnClient(GameVersion::screen) instanceof CelestiumSettingsScreen);

        context.runOnClient(client -> GameVersion.setScreen(client, new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(null, client.options)));
        context.waitTicks(5);
        check("the glow switch is still in Skin Customization", buttons().stream().anyMatch(text -> text.startsWith("Celestium Glow")));
        context.runOnClient(client -> GameVersion.setScreen(client, null));

        check("fabric.mod.json names the Mod Menu entrypoint", modJson().contains("\"modmenu\"") && modJson().contains("net.inklinggamer.celestium.client.CelestiumModMenu"));
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            Screen config = context.computeOnClient(client -> {
                try {
                    return (Screen) Class.forName("com.terraformersmc.modmenu.ModMenu").getMethod("getConfigScreen", String.class, Screen.class).invoke(null, "celestium", null);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            check("Mod Menu opens the Celestium settings", config instanceof CelestiumSettingsScreen);
            context.runOnClient(client -> GameVersion.setScreen(client, config));
            context.waitTicks(5);
            picture("modmenu-settings");
            context.runOnClient(client -> GameVersion.setScreen(client, null));
        } else {
            System.out.println("HUD AND SETTINGS: Mod Menu is not installed, only its entrypoint was checked");
        }
        context.waitTicks(3);
    }

    // ---- Shader packs ----

    private void shaders() {
        run("setblock 0 81 3 gold_ore", "setblock 0 82 3 gold_ore", "setblock 1 81 3 gold_ore", "tp @p 0.5 80 1.5 0 0",
                "item replace entity @p armor.head with celestium:celestium_helmet");
        equip("celestium:celestium_pickaxe");
        press("key.keyboard.x");
        context.waitTicks(10);
        int[] all = {0, 0, GUI_WIDTH, GUI_HEIGHT};
        for (String pack : VisionOutlineClientGameTest.shaderPacks()) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
            context.waitTicks(60);
            context.runOnClient(client -> {
                CelestiumClientOptions.setModeBadge(false);
                CelestiumClientOptions.setVeinSize(false);
                CelestiumClientOptions.setOreCounter(false);
            });
            BufferedImage off = picture("shaders-off-" + pack);
            context.runOnClient(client -> {
                CelestiumClientOptions.setModeBadge(true);
                CelestiumClientOptions.setVeinSize(true);
                CelestiumClientOptions.setOreCounter(true);
            });
            BufferedImage on = picture("shaders-on-" + pack);
            int counter = changed(on, off, new int[] {0, 0, GUI_WIDTH / 3, 30});
            int badge = count(on, off, new int[] {GUI_WIDTH / 2 + 91, GUI_HEIGHT - 22, GUI_WIDTH / 2 + 161, GUI_HEIGHT}, GRID_OFF);
            int vein = changed(on, off, new int[] {GUI_WIDTH / 2 - 12, GUI_HEIGHT / 2 + 8, GUI_WIDTH / 2 + 12, GUI_HEIGHT / 2 + 21});
            check(pack + ": counter " + counter + ", badge " + badge + ", vein number " + vein + " pixels", counter >= 200 && badge >= 100 && vein >= 20);
        }
        context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
        context.waitTicks(20);
        press("key.keyboard.x");
        run("fill -1 80 3 1 83 3 air", "item replace entity @p armor.head with air", "tp @p 0.5 80 0.5 0 0");
        equip("air");
    }

    // ---- Helpers ----

    private void defaults() {
        context.runOnClient(client -> {
            CelestiumClientOptions.setArmorGlow(true);
            CelestiumClientOptions.setModeBadge(true);
            CelestiumClientOptions.setVeinSize(true);
            CelestiumClientOptions.setOreCounter(true);
            CelestiumClientOptions.setOreCounterLayout(CelestiumOreCounter.Layout.ROW);
            CelestiumClientOptions.setOreCounterPosition(CelestiumOreCounter.Position.TOP_LEFT);
            client.options.mainHand().set(HumanoidArm.RIGHT);
            client.options.attackIndicator().set(AttackIndicatorStatus.CROSSHAIR);
        });
    }

    private void equip(String item) {
        run("item replace entity @p weapon.mainhand with " + item);
        context.waitTicks(10);
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }

    private void press(String key) {
        context.runOnClient(client -> KeyMapping.click(InputConstants.getKey(key)));
        context.waitTicks(10);
    }

    private void click(String text) {
        double[] middle = context.computeOnClient(client -> {
            AbstractWidget button = find(GameVersion.screen(client), text);
            if (button == null) {
                throw new AssertionError("No button " + text + " in " + buttons(GameVersion.screen(client)));
            }
            int scale = client.getWindow().getGuiScale();
            return new double[] {(button.getX() + button.getWidth() / 2.0D) * scale, (button.getY() + button.getHeight() / 2.0D) * scale};
        });
        context.getInput().setCursorPos(middle[0], middle[1]);
        context.waitTicks(2);
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
    }

    private List<String> buttons() {
        return context.computeOnClient(client -> buttons(GameVersion.screen(client)));
    }

    private static List<String> buttons(ContainerEventHandler parent) {
        List<String> texts = new ArrayList<>();
        if (parent == null) {
            return texts;
        }
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget) {
                texts.add(widget.getMessage().getString());
            }
            if (child instanceof ContainerEventHandler container) {
                texts.addAll(buttons(container));
            }
        }
        return texts;
    }

    private static AbstractWidget find(ContainerEventHandler parent, String text) {
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(text)) {
                return widget;
            }
            AbstractWidget found = child instanceof ContainerEventHandler container ? find(container, text) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String saved() {
        try {
            return Files.exists(CLIENT_FILE) ? Files.readString(CLIENT_FILE) : "";
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static String modJson() {
        return FabricLoader.getInstance().getModContainer("celestium").flatMap(mod -> mod.findPath("fabric.mod.json")).map(path -> {
            try {
                return Files.readString(path, StandardCharsets.UTF_8);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }).orElse("");
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static Object field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private BufferedImage picture(String name) {
        context.runOnClient(client -> {
            GameVersion.clearToasts(client);
            GameVersion.setOverlayMessage(client, net.minecraft.network.chat.Component.empty());
        });
        context.waitTicks(3);
        try {
            return ImageIO.read(GameVersion.takeScreenshot(context, String.format("hud-%02d-%s", shots++, name.replaceAll("[^A-Za-z0-9]+", "-"))).toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels in the box (GUI coordinates) that differ from the picture without the element and have about this color. */
    private static int count(BufferedImage image, BufferedImage base, int[] box, int rgb) {
        int found = 0;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                int pixel = image.getRGB(x, y) & 0xFFFFFF;
                if (pixel != (base.getRGB(x, y) & 0xFFFFFF) && distance(pixel, rgb) <= 6) {
                    found++;
                }
            }
        }
        return found;
    }

    private static int changed(BufferedImage image, BufferedImage base, int[] box) {
        int found = 0;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                if (distance(image.getRGB(x, y) & 0xFFFFFF, base.getRGB(x, y) & 0xFFFFFF) > 24) {
                    found++;
                }
            }
        }
        return found;
    }

    /** Pixels of about this color, changed or not. */
    private static int exact(BufferedImage image, int[] box, int rgb) {
        int found = 0;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                if (distance(image.getRGB(x, y) & 0xFFFFFF, rgb) <= 6) {
                    found++;
                }
            }
        }
        return found;
    }

    private static int badgePixels(BufferedImage image, int[] box) {
        return exact(image, box, GRID_ON) + exact(image, box, GRID_OFF) + exact(image, box, FORTUNE) + exact(image, box, SILK_TOUCH);
    }

    /** Changed pixels that are clearly yellow: much more red and green than blue. */
    private static int yellow(BufferedImage image, BufferedImage base, int[] box) {
        int found = 0;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                int pixel = image.getRGB(x, y);
                int red = pixel >> 16 & 255, green = pixel >> 8 & 255, blue = pixel & 255;
                if (distance(pixel & 0xFFFFFF, base.getRGB(x, y) & 0xFFFFFF) > 24 && red > blue + 60 && green > blue + 60) {
                    found++;
                }
            }
        }
        return found;
    }

    /** Box of the changed pixels in GUI coordinates, or null. */
    private static int[] bounds(BufferedImage image, BufferedImage base, int[] box) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                if (distance(image.getRGB(x, y) & 0xFFFFFF, base.getRGB(x, y) & 0xFFFFFF) > 24) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x);
                    y1 = Math.max(y1, y);
                }
            }
        }
        return x1 < 0 ? null : new int[] {x0 / SCALE, y0 / SCALE, x1 / SCALE + 1, y1 / SCALE + 1};
    }

    private static int width(BufferedImage image, BufferedImage base, int[] box) {
        int[] found = bounds(image, base, box);
        return found == null ? 0 : (found[2] - found[0]) * SCALE;
    }

    /** Light blue like the diamond in the ore picture: much more green and blue than red. */
    private static int cyan(BufferedImage image, int[] box) {
        int found = 0;
        for (int y = Math.max(0, box[1] * SCALE); y < Math.min(image.getHeight(), box[3] * SCALE); y++) {
            for (int x = Math.max(0, box[0] * SCALE); x < Math.min(image.getWidth(), box[2] * SCALE); x++) {
                int pixel = image.getRGB(x, y);
                int red = pixel >> 16 & 255, green = pixel >> 8 & 255, blue = pixel & 255;
                if (green > 190 && blue > 190 && red < green - 70) {
                    found++;
                }
            }
        }
        return found;
    }

    private static int distance(int a, int b) {
        return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255));
    }

    private void check(String name, boolean passed) {
        checks++;
        System.out.println("HUD AND SETTINGS " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) {
            failures.add(name);
        }
    }
}
