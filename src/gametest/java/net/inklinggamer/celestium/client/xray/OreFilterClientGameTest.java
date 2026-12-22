package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Block;

/** The ore filter screen of Celestium Vision and the ores of other mods, with shaders off and with every shader pack. */
public final class OreFilterClientGameTest implements FabricClientGameTest {
    private static final String[] MODDED = {"tin_ore", "deepslate_tin_ore", "ruby_ore", "nether_sulfur_ore", "nickel_iron_ore"};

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
        hideAll(false);

        try (var world = context.worldBuilder().create()) {
            server = world.getServer();
            // The modded ores stand on the left, Minecraft's on the right, all buried in stone.
            run("gamerule spawn_mobs false", "time set 6000", "weather clear", "gamemode creative @a",
                    "fill -12 79 -14 12 79 14 stone", "fill -12 80 -14 12 90 14 air", "fill -9 80 2 9 85 4 stone");
            for (int i = 0; i < MODDED.length; i++) {
                run("setblock " + (8 - i * 2) + " 82 3 celestium_vision_test:" + MODDED[i]);
            }
            run("setblock -2 82 3 celestium_vision_test:untagged_ore", "setblock -4 82 3 diamond_ore", "setblock -6 82 3 deepslate_diamond_ore", "setblock -8 82 3 gold_ore",
                    "tp @a 0.5 80 -6.5 0 0", "item replace entity @a armor.head with celestium:celestium_helmet");
            context.waitFor(client -> client.player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CELESTIUM_HELMET));
            GameVersion.waitForChunksRender(world);
            context.waitTicks(40);

            checkTypes();
            BufferedImage off = picture("vision-off", "shaders off");
            press("key.keyboard.x");
            checkDrawing("shaders off", off);
            checkScreen(off);
            if (iris) {
                for (String pack : VisionOutlineClientGameTest.shaderPacks()) {
                    press("key.keyboard.x");
                    context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                    context.waitTicks(60);
                    BufferedImage packOff = picture("vision-off", pack);
                    press("key.keyboard.x");
                    checkDrawing(pack, packOff);
                }
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
                context.waitTicks(20);
            }
        } finally {
            hideAll(false);
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("The ore filter is wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private void checkTypes() {
        String types = context.computeOnClient(client -> CelestiumOrePalette.types().stream().map(CelestiumOrePalette.OreType::key).collect(Collectors.joining(",")));
        check("the types are " + types, types.equals("coal,iron,copper,gold,redstone,lapis,emerald,diamond,quartz,netherite_scrap,ruby,sulfur,tin"));
        check("both tin ores have one color", color("tin_ore").equals(color("deepslate_tin_ore")));
        check("an iron ore of another mod has the color of iron", color("nickel_iron_ore").equals(new OreColor(196, 196, 196)));
        check("a block without an ore tag is no ore", color("untagged_ore") == null);
        OreColor tin = color("tin_ore");
        check("tin is pale teal like its texture: " + tin, tin.green() > tin.red() + 20 && tin.blue() > tin.red() + 15);
        OreColor ruby = color("ruby_ore");
        check("ruby is red like its texture: " + ruby, ruby.red() >= 200 && ruby.green() < 90 && ruby.blue() > ruby.green());
        OreColor sulfur = color("nether_sulfur_ore");
        check("sulfur is yellow like its texture, not red like netherrack: " + sulfur, sulfur.red() > 190 && sulfur.green() > 180 && sulfur.blue() < 120);
        long colors = context.computeOnClient(client -> CelestiumOrePalette.types().stream().map(CelestiumOrePalette.OreType::color).distinct().count());
        check("every type has its own color", colors == 13);
    }

    /** The two halves of the picture: modded ores on the left, Minecraft's on the right. */
    private void checkDrawing(String shaders, BufferedImage off) {
        hideAll(false);
        BufferedImage all = picture("all", shaders);
        hideAll(true);
        BufferedImage none = picture("none", shaders);
        context.runOnClient(client -> CelestiumClientOptions.setOresHidden(List.of("diamond", "gold"), false));
        context.waitTicks(5);
        BufferedImage minecraftOnly = picture("minecraft-only", shaders);
        hideAll(false);
        int left = changed(off, all, true), right = changed(off, all, false);
        check("modded ores, " + shaders + ": " + left + " pixels, at least 1500 needed", left >= 1500);
        check("Minecraft's ores, " + shaders + ": " + right + " pixels, at least 800 needed", right >= 800);
        int leftHidden = changed(off, none, true) + changed(off, none, false);
        check("everything hidden, " + shaders + ": " + leftHidden + " pixels, at most 150 allowed", leftHidden <= 150);
        int leftOnly = changed(off, minecraftOnly, true), rightOnly = changed(off, minecraftOnly, false);
        check("only diamond and gold, " + shaders + ": " + leftOnly + " and " + rightOnly + " pixels", leftOnly <= 100 && rightOnly >= right * 0.8D);
    }

    private void checkScreen(BufferedImage off) {
        press("key.keyboard.z");
        check("the key opens the screen", context.computeOnClient(client -> GameVersion.screen(client) instanceof CelestiumOreFilterScreen));
        picture("screen", "top");
        click("Diamond Ore");
        check("one click hides diamonds (hidden: " + hidden() + ")", hidden().equals("diamond") && saved().contains("hiddenOres=diamond"));
        click("Hide All");
        check("Hide All hides every type", context.computeOnClient(client -> CelestiumOrePalette.types().stream().allMatch(type -> CelestiumClientOptions.isOreHidden(type.key()))));
        click("Gold Ore");
        check("one click shows gold again", !hidden().contains("gold") && hidden().contains("diamond"));
        picture("screen", "mostly off");
        context.runOnClient(client -> ((CelestiumOreFilterScreen) GameVersion.screen(client)).children().forEach(child -> child.mouseScrolled(200, 120, 0, -50)));
        context.waitTicks(3);
        picture("screen", "bottom");
        click("\u25A0 Tin Ore");
        check("ores of other mods have a switch", !hidden().contains("tin"));
        context.setScreen(() -> null);
        context.waitTicks(5);
        BufferedImage goldAndTin = picture("gold-and-tin", "shaders off");
        check("Vision follows the switches", changed(off, goldAndTin, true) >= 400 && changed(off, goldAndTin, false) >= 200);
        press("key.keyboard.z");
        click("Show All");
        check("Show All shows every type", hidden().isEmpty() && saved().contains("hiddenOres=\n") || hidden().isEmpty() && saved().contains("hiddenOres=\r"));
        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    private OreColor color(String name) {
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("celestium_vision_test", name));
        return context.computeOnClient(client -> CelestiumOrePalette.getColor(block));
    }

    private String hidden() {
        return context.computeOnClient(client -> CelestiumOrePalette.types().stream().map(CelestiumOrePalette.OreType::key)
                .filter(CelestiumClientOptions::isOreHidden).collect(Collectors.toCollection(TreeSet::new)).stream().collect(Collectors.joining(",")));
    }

    private static String saved() {
        try {
            return Files.readString(FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties"));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void hideAll(boolean hidden) {
        context.runOnClient(client -> CelestiumClientOptions.setOresHidden(
                client.level == null ? List.of("coal", "iron", "copper", "gold", "redstone", "lapis", "emerald", "diamond", "quartz", "netherite_scrap", "ruby", "sulfur", "tin")
                        : CelestiumOrePalette.types().stream().map(CelestiumOrePalette.OreType::key).toList(), hidden));
        context.waitTicks(5);
    }

    private void press(String key) {
        context.runOnClient(client -> KeyMapping.click(InputConstants.getKey(key)));
        context.waitTicks(10);
    }

    private void click(String text) {
        // [Phase 11] The screen has more rows now: scroll like a player until the button is above the footer.
        for (int tries = 0; tries < 20 && context.computeOnClient(client -> {
            AbstractWidget button = find(GameVersion.screen(client), text);
            // Rows below the visible part are not placed yet and report y 0.
            return button != null && (button.getY() < 36 || button.getY() + button.getHeight() > client.getWindow().getGuiScaledHeight() - 36);
        }); tries++) {
            double[] center = context.computeOnClient(client -> new double[] {client.getWindow().getWidth() / 2.0D, client.getWindow().getHeight() / 2.0D});
            context.getInput().setCursorPos(center[0], center[1]);
            context.getInput().scroll(-1.0D);
            context.waitTicks(2);
        }
        double[] middle = context.computeOnClient(client -> {
            AbstractWidget button = find(GameVersion.screen(client), text);
            if (button == null) {
                throw new AssertionError("No button " + text);
            }
            int scale = client.getWindow().getGuiScale();
            return new double[] {(button.getX() + button.getWidth() / 2.0D) * scale, (button.getY() + button.getHeight() / 2.0D) * scale};
        });
        context.getInput().setCursorPos(middle[0], middle[1]);
        context.waitTicks(2);
        // The attack key is the left mouse button, which has another number since 26.3.
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
    }

    private static AbstractWidget find(ContainerEventHandler parent, String text) {
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget && widget.getMessage().getString().contains(text)) {
                return widget;
            }
            AbstractWidget found = child instanceof ContainerEventHandler container ? find(container, text) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private BufferedImage picture(String name, String shaders) {
        try {
            return ImageIO.read(GameVersion.takeScreenshot(context, "ore-filter-" + name + "-" + shaders.replaceAll("[^A-Za-z0-9]+", "-")).toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels that differ clearly, in the strip where the buried ores are, left or right of the middle. */
    private static int changed(BufferedImage before, BufferedImage after, boolean left) {
        int count = 0;
        for (int y = (int) (after.getHeight() * 0.36D); y < after.getHeight() * 0.5D; y++) {
            for (int x = (int) (after.getWidth() * (left ? 0.1D : 0.52D)); x < after.getWidth() * (left ? 0.48D : 0.9D); x++) {
                int a = before.getRGB(x, y), b = after.getRGB(x, y);
                count += Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255)) > 60 ? 1 : 0;
            }
        }
        return count;
    }

    private void check(String name, boolean passed) {
        System.out.println("OREFILTER " + (passed ? "PASS " : "FAIL ") + name);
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
