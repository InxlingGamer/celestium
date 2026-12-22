package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.config.CelestiumServerConfig;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.player;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/** Opens worlds with different config/celestium-server.properties files and checks that every switch and number does what it says. */
public final class ServerConfigClientGameTest implements FabricClientGameTest {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-server.properties");
    private static final Path LOG = FabricLoader.getInstance().getGameDir().resolve("logs/latest.log");
    private static final String WRONG = """
            celestiumVision=maybe
            visionRange=1000
            wardenChanges=
            growthAura=1
            growthAuraRange=-5
            growthAuraSpeed=20.5
            groundSlamCooldown=half a minute
            anvilWithoutLimit=false
            dropsNeverDespawn=no
            treeFelling=off
            veinMining=yes
            veinMiningLimit=0
            areaMining=true
            doubleJump=TRUE
            glideBoost=2
            wallClimb=true
            sculkSymbiote=
            """;
    /** [Phase 11] The settings that came after phase 10, at their defaults, for the files that test the older ones. */
    private static final String NEWER = "veinMining=true\nveinMiningLimit=128\nareaMining=true\ndoubleJump=true\nglideBoost=true\nwallClimb=true\nsculkSymbiote=true\n";

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private TestWorldSave save;
    private String scene;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(8);
        });
        context.getInput().resizeWindow(854, 480);
        try {
            delete();
            open("no file", List.of(), CelestiumSettings.DEFAULTS, true);
            check("the file was created with all explanations", Files.isRegularFile(FILE) && text(FILE).equals(defaultFile()));
            log("the new file:\n" + text(FILE));

            write("celestiumVision=false\nvisionRange=16\nwardenChanges=false\ngrowthAura=false\ngrowthAuraRange=50\ngrowthAuraSpeed=20\ngroundSlamCooldown=30\nanvilsWithoutLimit=false\ndropsNeverDespawn=false\ntreeFelling=false\n"
                    + "veinMining=false\nveinMiningLimit=128\nareaMining=false\ndoubleJump=false\nglideBoost=false\nwallClimb=false\nsculkSymbiote=false\n");
            open("everything off", List.of(), new CelestiumSettings(false, 16, false, false, 50, 20, 30, false, false, false,
                    false, 128, false, false, false, false, false), true);

            write("celestiumVision=true\nvisionRange=5\nwardenChanges=true\ngrowthAura=true\ngrowthAuraRange=3\ngrowthAuraSpeed=5\ngroundSlamCooldown=2\nanvilsWithoutLimit=true\ndropsNeverDespawn=true\ntreeFelling=true\n" + NEWER);
            open("small numbers", List.of(), new CelestiumSettings(true, 5, true, true, 3, 5, 2, true, true, true), true);

            write("celestiumVision=true\nvisionRange=64\nwardenChanges=true\ngrowthAura=true\ngrowthAuraRange=70\ngrowthAuraSpeed=100\ngroundSlamCooldown=0\nanvilsWithoutLimit=true\ndropsNeverDespawn=true\ntreeFelling=true\n" + NEWER);
            open("large numbers", List.of(), new CelestiumSettings(true, 64, true, true, 70, 100, 0, true, true, true), true);

            write(WRONG);
            open("every value wrong", List.of(
                    "'celestiumVision' is 'maybe', but it must be true or false. Celestium uses the default: true",
                    "'visionRange' is '1000', but it must be a whole number from 1 to 64. Celestium uses the default: 16",
                    "'wardenChanges' is '', but it must be true or false. Celestium uses the default: true",
                    "'growthAura' is '1', but it must be true or false. Celestium uses the default: true",
                    "'growthAuraRange' is '-5', but it must be a whole number from 1 to 500. Celestium uses the default: 50",
                    "'growthAuraSpeed' is '20.5', but it must be a whole number from 2 to 100. Celestium uses the default: 20",
                    "'groundSlamCooldown' is 'half a minute', but it must be a whole number from 0 to 3600. Celestium uses the default: 30",
                    "'anvilsWithoutLimit' is missing. Celestium uses the default: true",
                    "'dropsNeverDespawn' is 'no', but it must be true or false. Celestium uses the default: true",
                    "'treeFelling' is 'off', but it must be true or false. Celestium uses the default: true",
                    "'veinMining' is 'yes', but it must be true or false. Celestium uses the default: true",
                    "'veinMiningLimit' is '0', but it must be a whole number from 1 to 1024. Celestium uses the default: 128",
                    "'glideBoost' is '2', but it must be true or false. Celestium uses the default: true",
                    "'sculkSymbiote' is '', but it must be true or false. Celestium uses the default: true",
                    "there is no setting 'anvilWithoutLimit'. Celestium ignores it."), CelestiumSettings.DEFAULTS, true);
            check("a file with mistakes is not overwritten", text(FILE).equals(WRONG));

            write("\\uXYZ");
            open("damaged file", List.of("the file is damaged"), CelestiumSettings.DEFAULTS, false);
            Files.write(FILE, new byte[] {0, -1, -2, 'a', 0, 13, 10, -128, 61, 7});
            open("not a text file", List.of("'celestiumVision' is missing", "'anvilsWithoutLimit' is missing", "'dropsNeverDespawn' is missing", "'treeFelling' is missing"), CelestiumSettings.DEFAULTS, false);
            delete();
            Files.createDirectory(FILE);
            open("a folder with that name", List.of("could not be read or created. Celestium uses the default for every setting."), CelestiumSettings.DEFAULTS, false);
        } catch (IOException error) {
            throw new AssertionError(error);
        } finally {
            // The other tests expect the defaults.
            delete();
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("The server config is wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private void open(String name, List<String> problems, CelestiumSettings expected, boolean everything) {
        scene = name;
        int logStart = text(LOG).length();
        try (var world = save == null ? context.worldBuilder().create() : save.open()) {
            server = world.getServer();
            save = world.getWorldSave();
            run("gamerule spawn_mobs false", "gamerule natural_health_regeneration false", "gamerule random_tick_speed 0", "gamemode survival @a",
                    "effect give @a resistance infinite 4 true", "fill -20 79 -20 20 79 20 stone", "tp @a 0.5 80 0.5 0 -30");
            context.waitTicks(40);
            check("the world opens and uses " + expected, CelestiumSettings.server().equals(expected));
            check("the player got these values: " + CelestiumSettings.client(), CelestiumSettings.client().equals(expected));
            List<String> lines = text(LOG).substring(logStart).lines().filter(line -> line.contains("config/celestium-server.properties")).toList();
            log("log lines: " + lines);
            check("the log names every problem", problems.stream().allMatch(problem -> lines.stream().anyMatch(line -> line.contains(problem)))
                    && (problems.isEmpty() ? lines.isEmpty() : !lines.isEmpty()) && (!everything || lines.size() == problems.size()));
            if (everything) {
                checkVision(expected);
                checkTooltips(expected);
                checkWarden(expected);
                checkGrowthAura(expected);
                checkGroundSlam(expected);
                checkAnvil(expected);
            }
        }
    }

    private void checkVision(CelestiumSettings expected) {
        int range = expected.visionRange();
        for (int distance : new int[] {range, range + 1}) {
            for (String place : List.of(distance + " 80 0", -distance + " 80 0", "0 80 " + distance, "0 80 " + -distance, "0 " + (80 + distance) + " 0", "0 " + (80 - distance) + " 0")) {
                run("setblock " + place + " diamond_ore");
            }
        }
        run("item replace entity @p armor.head with celestium:celestium_helmet");
        context.waitTicks(20);
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.empty()));
        context.getInput().pressKey(InputConstants.getKey("key.keyboard.x"));
        context.waitTicks(5);
        boolean active = context.computeOnClient(client -> (boolean) read(CelestiumXrayController.class, null, "xrayEnabledByPlayer"));
        String message = context.computeOnClient(client -> ((Component) read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "overlayMessageString")).getString()).replaceAll("§.", "");
        check("Vision is " + (expected.celestiumVision() ? "allowed" : "off") + ": " + message, active == expected.celestiumVision()
                && message.equals(expected.celestiumVision() ? "Celestium Vision enabled" : "Celestium Vision is turned off in the server settings"));
        int shown = context.computeOnClient(client -> {
            Object cache = read(CelestiumXrayController.class, null, "CACHE");
            int ores = 0;
            for (Object batch : (List<?>) read(cache.getClass(), cache, "batches")) {
                ores += (int) read(batch.getClass(), batch, "oreCount");
            }
            return ores;
        });
        check("Vision shows the six ores " + range + " blocks away and not the ones behind them: " + shown, shown == (expected.celestiumVision() ? 6 : 0));
        GameVersion.takeScreenshot(context, "config-vision-" + scene.replace(' ', '-'));
        run("clear @p");
        context.waitTicks(5);
        for (int distance : new int[] {range, range + 1}) {
            for (String place : List.of(distance + " 80 0", -distance + " 80 0", "0 80 " + distance, "0 80 " + -distance, "0 " + (80 + distance) + " 0", "0 " + (80 - distance) + " 0")) {
                run("setblock " + place + " air");
            }
        }
        run("fill -20 79 -20 20 79 20 stone");
    }

    private void checkTooltips(CelestiumSettings expected) {
        context.getInput().holdShift();
        context.waitTick();
        List<String> helmet = tooltip(ModItems.CELESTIUM_HELMET);
        List<String> hoe = tooltip(ModItems.CELESTIUM_HOE);
        List<String> pickaxe = tooltip(ModItems.CELESTIUM_PICKAXE);
        context.getInput().releaseShift();
        context.waitTick();
        boolean vision = expected.celestiumVision();
        check("the helmet tooltip " + (vision ? "names Vision and its two keys" : "does not promise Vision") + ": " + helmet,
                helmet.contains("Breathe underwater, never starve, never go blind")
                        && helmet.contains("See ores through walls with Celestium Vision") == vision
                        && helmet.contains("X: Celestium Vision on or off") == vision
                        && helmet.contains("Z: choose which ores it shows") == vision);
        String aura = "Crops around you grow about " + expected.growthAuraSpeed() + " times faster";
        check("the hoe tooltip " + (expected.growthAura() ? "says: " + aura : "does not promise the aura") + ": " + hoe,
                hoe.contains("Harvests and replants ripe crops in 3x3") && hoe.stream().anyMatch(line -> line.contains("ripe crop: harvest 3x3"))
                        && (expected.growthAura() ? hoe.contains(aura) : hoe.stream().noneMatch(line -> line.contains("Crops around you"))));
        // [Phase 11] With everything off the pickaxe has no vein mining and no 3x3; the customization suite checks those lines.
        check("other tooltips stay complete: " + pickaxe, expected.veinMining()
                ? pickaxe.size() >= 8 && pickaxe.contains("Breaks a whole ore vein at once") : pickaxe.contains("Mines with Fortune or Silk Touch"));
    }

    private void checkWarden(CelestiumSettings expected) {
        boolean changed = expected.wardenChanges();
        server.runOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            Warden warden = GameVersion.WARDEN.create(level, EntitySpawnReason.COMMAND);
            warden.setNoAi(true);
            warden.snapTo(6.5D, 80.0D, 4.5D);
            level.addFreshEntity(warden);
        });
        context.waitTicks(10);
        int bars = context.computeOnClient(client -> {
            Object overlay = read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "bossOverlay");
            return ((Map<?, ?>) read(overlay.getClass(), overlay, "events")).size();
        });
        check("the Warden has " + (changed ? "a" : "no") + " boss bar", bars == (changed ? 1 : 0));
        server.runOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            ServerPlayer player = player(minecraft);
            Warden warden = level.getEntitiesOfClass(Warden.class, player.getBoundingBox().inflate(20)).getFirst();
            warden.setHealth(warden.getMaxHealth() / 2);
            Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
            boolean hurt = warden.hurtServer(level, level.damageSources().arrow(arrow, player), 5.0F);
            check("an arrow " + (changed ? "does nothing" : "hurts the Warden") + " below 70% health", hurt != changed && warden.getHealth() < warden.getMaxHealth() / 2 != changed);
            warden.discard();
            Warden other = GameVersion.WARDEN.create(level, EntitySpawnReason.COMMAND);
            other.setNoAi(true);
            other.snapTo(6.5D, 80.0D, 4.5D);
            level.addFreshEntity(other);
            ItemStack mace = new ItemStack(Items.MACE);
            player.setItemSlot(EquipmentSlot.MAINHAND, mace);
            float before = other.getHealth();
            player.attack(other);
            check("scene: the mace hit", other.getHealth() < before);
            check("a mace hit costs " + (changed ? "extra" : "the normal") + " durability: " + mace.getDamageValue(), changed ? mace.getDamageValue() > 1 : mace.getDamageValue() == 1);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            other.discard();
        });
        context.waitTicks(5);
    }

    /** Calls the code that gives crops their random ticks, with random numbers that never let the wart grow, and counts the ticks. */
    private void checkGrowthAura(CelestiumSettings expected) {
        int range = expected.growthAuraRange();
        for (int distance : new int[] {range, range + 1}) {
            run("setblock 0 79 " + distance + " soul_sand", "setblock 0 80 " + distance + " nether_wart");
        }
        for (boolean offhand : new boolean[] {false, true}) {
            run("clear @p", "item replace entity @p weapon." + (offhand ? "offhand" : "mainhand") + " with celestium:celestium_hoe");
            context.waitTicks(5);
            int near = wartTicks(range);
            int far = wartTicks(range + 1);
            int speed = expected.growthAura() ? expected.growthAuraSpeed() : 1;
            check("a crop " + range + " blocks away grows " + speed + " times as fast, one block further normally: " + near + " and " + far, near == speed && far == 1);
        }
        run("clear @p");
        for (int distance : new int[] {range, range + 1}) {
            run("setblock 0 80 " + distance + " air", "setblock 0 79 " + distance + " " + (distance <= 20 ? "stone" : "air"));
        }
    }

    private int wartTicks(int distance) {
        return server.computeOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            BlockPos pos = new BlockPos(0, 80, distance);
            BlockState state = level.getBlockState(pos);
            check("scene: the wart stands at " + distance, state.is(Blocks.NETHER_WART));
            int[] ticks = new int[1];
            RandomSource random = (RandomSource) Proxy.newProxyInstance(RandomSource.class.getClassLoader(), new Class<?>[] {RandomSource.class}, (proxy, method, arguments) -> {
                ticks[0]++;
                return 5;
            });
            Method growth = Arrays.stream(ServerLevel.class.getDeclaredMethods()).filter(method -> method.getName().contains("celestium$boostCelestiumHoeCropGrowth")).findFirst().orElseThrow();
            growth.setAccessible(true);
            try {
                growth.invoke(level, state, level, pos, random);
            } catch (IllegalAccessException | InvocationTargetException error) {
                throw new AssertionError(error);
            }
            return ticks[0];
        });
    }

    @SuppressWarnings("unchecked")
    private void checkGroundSlam(CelestiumSettings expected) {
        int cooldown = expected.groundSlamCooldown() * 20;
        int[] left = server.computeOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            AttachmentType<Long> lastSlam = (AttachmentType<Long>) read(CelestiumShovelManager.class, null, "LAST_SLAM");
            int[] result = new int[2];
            player.setAttached(lastSlam, player.level().getGameTime());
            result[0] = CelestiumShovelManager.getSlamCooldown(player);
            player.setAttached(lastSlam, player.level().getGameTime() - cooldown);
            result[1] = CelestiumShovelManager.getSlamCooldown(player);
            return result;
        });
        check("the next slam is possible after " + cooldown + " ticks: " + left[0] + ", then " + left[1], left[0] == cooldown && left[1] == 0);

        run("tp @p 0.5 80 0.5 0 90", "item replace entity @p weapon.mainhand with celestium:celestium_shovel");
        context.waitTicks(10);
        long first = slam();
        long second = slam();
        context.waitTicks(Math.min(cooldown, 60) + 5);
        long third = slam();
        check("a slam works at once, a second one " + (cooldown == 0 ? "too" : "does not") + ", a third one after the wait: " + first + ", " + second + ", " + third,
                first >= 0 && second > first == cooldown < 20 && third > second == cooldown <= 60);
        run("clear @p", "tp @p 0.5 80 0.5 0 0");
        context.waitTicks(5);
    }

    /** A real slam. Returns the game time of the last slam that counted. */
    @SuppressWarnings("unchecked")
    private long slam() {
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().holdKeyFor(options -> options.keyAttack, 2);
        context.waitFor(client -> client.player.onGround());
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(10);
        return server.computeOnServer(minecraft -> player(minecraft).getAttached((AttachmentType<Long>) read(CelestiumShovelManager.class, null, "LAST_SLAM")));
    }

    private void checkAnvil(CelestiumSettings expected) {
        boolean free = expected.anvilsWithoutLimit();
        run("setblock 0 80 2 anvil", "experience set @p 500 levels");
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            ContainerLevelAccess access = ContainerLevelAccess.create(minecraft.overworld(), new BlockPos(0, 80, 2));
            player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new AnvilMenu(id, inventory, access), Component.literal("Anvil")));
        });
        context.waitForScreen(AnvilScreen.class);
        checkRepair("a netherite sword", used(Items.NETHERITE_SWORD), new ItemStack(Items.NETHERITE_INGOT), free);
        checkRepair("a Celestium sword", used(ModItems.CELESTIUM_SWORD), new ItemStack(ModItems.CELESTIUM), true);
        checkRepair("a Celestium Chestplate with an elytra", new ItemStack(ModItems.CELESTIUM_CHESTPLATE), new ItemStack(Items.ELYTRA), true);
        checkRepair("an elytra with a Celestium Chestplate", new ItemStack(Items.ELYTRA), new ItemStack(ModItems.CELESTIUM_CHESTPLATE), true);
        checkRename("a netherite sword", used(Items.NETHERITE_SWORD), free ? 46 : 39);
        checkRename("a Celestium sword", used(ModItems.CELESTIUM_SWORD), 46);
        context.setScreen(() -> null);
        server.runOnServer(minecraft -> player(minecraft).closeContainer());
        run("setblock 0 80 2 air", "clear @p", "kill @e[type=item]");
        context.waitTicks(5);
    }

    private static ItemStack used(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() / 2);
        stack.set(DataComponents.REPAIR_COST, 45);
        return stack;
    }

    private void checkRepair(String name, ItemStack item, ItemStack addition, boolean allowed) {
        fill(item, addition);
        int cost = server.computeOnServer(minecraft -> ((AnvilMenu) player(minecraft).containerMenu).getCost());
        boolean result = server.computeOnServer(minecraft -> player(minecraft).containerMenu.getSlot(2).hasItem() && player(minecraft).containerMenu.getSlot(2).mayPickup(player(minecraft)));
        String label = anvilLabel();
        GameVersion.takeScreenshot(context, "config-anvil-" + scene.replace(' ', '-') + "-" + name.replace(' ', '-'));
        check(name + " for " + cost + " levels is " + (allowed ? "allowed" : "too expensive") + ", the screen says: " + label, cost >= 40 && result == allowed
                && label.equals(allowed ? "Enchantment Cost: " + cost : "Too Expensive!"));
        fill(ItemStack.EMPTY, ItemStack.EMPTY);
    }

    private void checkRename(String name, ItemStack item, int expectedCost) {
        fill(item, ItemStack.EMPTY);
        int cost = server.computeOnServer(minecraft -> {
            AnvilMenu menu = (AnvilMenu) player(minecraft).containerMenu;
            menu.setItemName("Test");
            return menu.getSlot(2).hasItem() ? menu.getCost() : -1;
        });
        check("a new name for " + name + " costs " + expectedCost + " levels: " + cost, cost == expectedCost);
        fill(ItemStack.EMPTY, ItemStack.EMPTY);
    }

    private void fill(ItemStack item, ItemStack addition) {
        server.runOnServer(minecraft -> {
            var menu = player(minecraft).containerMenu;
            menu.getSlot(0).set(item.copy());
            menu.getSlot(1).set(addition.copy());
        });
        context.waitTicks(5);
    }

    private String anvilLabel() {
        return context.computeOnClient(client -> {
            GuiRenderState state = new GuiRenderState();
            GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(client, state, 0, 0);
            Method labels = Arrays.stream(AnvilScreen.class.getDeclaredMethods()).filter(method -> method.getName().equals("extractLabels")).findFirst().orElseThrow();
            labels.setAccessible(true);
            try {
                // Minecraft 26.4 no longer gives this method the place of the mouse.
                labels.invoke(GameVersion.screen(client), labels.getParameterCount() == 1 ? new Object[] {graphics} : new Object[] {graphics, 0, 0});
            } catch (IllegalAccessException | InvocationTargetException error) {
                throw new AssertionError(error);
            }
            List<String> found = new ArrayList<>();
            state.forEachText(text -> {
                StringBuilder drawn = new StringBuilder();
                ((FormattedCharSequence) read(text.getClass(), text, "text")).accept((index, style, codePoint) -> {
                    drawn.appendCodePoint(codePoint);
                    return true;
                });
                found.add(drawn.toString());
            });
            return found.stream().filter(line -> line.contains("Cost") || line.contains("Expensive")).findFirst().orElse("nothing in " + found);
        });
    }

    private List<String> tooltip(Item item) {
        return context.computeOnClient(client -> Screen.getTooltipFromItem(client, new ItemStack(item)).stream().map(Component::getString).toList());
    }

    private static String defaultFile() {
        try {
            Method method = CelestiumServerConfig.class.getDeclaredMethod("defaultFile");
            method.setAccessible(true);
            return (String) method.invoke(null);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void write(String content) throws IOException {
        Files.writeString(FILE, content);
    }

    private static void delete() {
        try {
            Files.deleteIfExists(FILE);
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }

    private static String text(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }

    private void check(String name, boolean passed) {
        String line = scene + ": " + name;
        log((passed ? "PASS " : "FAIL ") + line);
        if (!passed) {
            failures.add(line);
        }
    }

    private static void log(String message) {
        System.out.println("CONFIG " + message);
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }
}
