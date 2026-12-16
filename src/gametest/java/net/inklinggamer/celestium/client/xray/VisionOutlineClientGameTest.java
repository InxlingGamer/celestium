package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Counts the colored pixels that Celestium Vision really draws, with shaders off and with every pack in the shaderpacks folder.
 * The ores are buried in stone, so without working outlines the picture has no bright colors at all.
 */
public final class VisionOutlineClientGameTest implements FabricClientGameTest {
    private static final int MINIMUM_PIXELS = 4000;
    /** More than this is something else on the screen, such as the red loading screen. */
    private static final int MAXIMUM_PIXELS = 8000;
    private static final int MAXIMUM_PIXELS_WHEN_OFF = 100;
    private static final String[] ORES = {"diamond_ore", "gold_ore", "iron_ore", "emerald_ore", "redstone_ore", "lapis_ore",
            "copper_ore", "coal_ore", "ancient_debris"};

    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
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
            var server = world.getServer();
            for (String command : new String[] {"gamerule spawn_mobs false", "time set 6000", "weather clear", "gamemode creative @a",
                    "fill -12 79 -14 12 79 14 stone", "fill -12 80 -14 12 90 14 air", "fill -8 80 2 8 85 4 stone"}) {
                server.runCommand(command);
            }
            for (int i = 0; i < ORES.length; i++) {
                server.runCommand("setblock " + (i * 2 - 8) + " 82 3 " + ORES[i]);
            }
            server.runCommand("tp @a 0.5 80 -6.5 0 0");
            server.runCommand("item replace entity @a armor.head with celestium:celestium_helmet");
            context.waitFor(client -> client.player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CELESTIUM_HELMET));
            GameVersion.waitForChunksRender(world);
            context.waitTicks(40);

            measure(context, "shaders off, Vision off", false);
            toggleVision(context);
            measure(context, "shaders off", true);
            if (iris) {
                for (String pack : shaderPacks()) {
                    context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                    context.waitTicks(60);
                    measure(context, pack, true);
                }
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
                context.waitTicks(20);
                measure(context, "shaders off again", true);
            }

            CompletableFuture<Void> reload = context.computeOnClient(client -> client.reloadResourcePacks());
            context.waitFor(client -> reload.isDone(), 6000);
            context.waitTicks(100);
            measure(context, "after a resource reload", true);
            server.runCommand("execute in the_nether run tp @a 0.5 80 -6.5 0 0");
            context.waitTicks(60);
            server.runCommand("execute in overworld run tp @a 0.5 80 -6.5 0 0");
            GameVersion.waitForChunksRender(world);
            context.waitTicks(40);
            toggleVision(context);
            measure(context, "after a trip to the Nether", true);
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("Vision outlines are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private static void toggleVision(ClientGameTestContext context) {
        context.runOnClient(client -> KeyMapping.click(InputConstants.getKey("key.keyboard.x")));
        context.waitTicks(10);
    }

    private static List<String> shaderPacks() {
        Path folder = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
        try (var files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".zip")).sorted().toList();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void measure(ClientGameTestContext context, String scene, boolean visionOn) {
        int pixels = brightPixels(GameVersion.takeScreenshot(context, "outlines-" + scene.replaceAll("[^A-Za-z0-9]+", "-")));
        boolean passed = visionOn ? pixels > MINIMUM_PIXELS && pixels < MAXIMUM_PIXELS : pixels < MAXIMUM_PIXELS_WHEN_OFF;
        System.out.println("OUTLINES " + (passed ? "PASS " : "FAIL ") + scene + ": " + pixels + " pixels");
        if (!passed) {
            failures.add(scene + ": " + pixels + " pixels");
        }
    }

    /** Strongly colored pixels in the strip of the picture where the buried ores are. */
    private static int brightPixels(Path screenshot) {
        BufferedImage image;
        try {
            image = ImageIO.read(screenshot.toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        int count = 0;
        for (int y = (int) (image.getHeight() * 0.38D); y < image.getHeight() * 0.49D; y++) {
            for (int x = (int) (image.getWidth() * 0.12D); x < image.getWidth() * 0.88D; x++) {
                int color = image.getRGB(x, y);
                int red = color >> 16 & 255;
                int green = color >> 8 & 255;
                int blue = color & 255;
                if (Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) > 70) {
                    count++;
                }
            }
        }
        return count;
    }
}
