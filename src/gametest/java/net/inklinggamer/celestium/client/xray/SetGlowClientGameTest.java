package net.inklinggamer.celestium.client.xray;

import com.mojang.authlib.GameProfile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The glow of the full armor set on other players and on the own player, with shaders off and with every shader pack. */
public final class SetGlowClientGameTest implements FabricClientGameTest {
    private static final int OTHER_PLAYER = 900001;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        context.runOnClient(client -> {
            client.options.renderDistance().set(6);
            client.options.pauseOnLostFocus = false;
            // Messages from the server would count as glowing pixels. GameVersion clears those about screenshots on 26.1.
            client.options.chatVisibility().set(ChatVisiblity.HIDDEN);
        });
        context.getInput().resizeWindow(854, 480);
        if (iris) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
        }

        try (var world = context.worldBuilder().create()) {
            for (String command : new String[] {"gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false",
                    "gamerule send_command_feedback false", "weather clear", "time set 18000", "gamemode survival @a", "effect give @a resistance infinite 4 true",
                    "fill -20 79 -20 20 79 20 stone", "fill -20 80 -20 20 90 20 air", "fill -8 80 5 8 88 5 stone", "tp @a 0.5 80 0.5 0 0"}) {
                world.getServer().runCommand(command);
            }
            context.waitTicks(200);
            context.runOnClient(client -> {
                RemotePlayer other = new RemotePlayer(client.level, new GameProfile(new UUID(7, 1), "Other"));
                other.setId(OTHER_PLAYER);
                other.snapTo(0.5D, 80.0D, 3.5D, 180.0F, 0.0F);
                other.setYBodyRot(180.0F);
                other.setYHeadRot(180.0F);
                client.level.addEntity(other);
            });

            checkOtherPlayer("shaders off");
            checkOption();
            checkOwnPlayer(world.getServer()::runCommand);
            if (iris) {
                for (String pack : VisionOutlineClientGameTest.shaderPacks()) {
                    context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                    context.waitTicks(60);
                    checkOtherPlayer(pack);
                }
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
                context.waitTicks(20);
            }
        }

        context.runOnClient(client -> client.options.chatVisibility().set(ChatVisiblity.FULL));
        if (!failures.isEmpty()) {
            throw new AssertionError("The glow of the armor set is wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private void checkOtherPlayer(String shaders) {
        BufferedImage partial = other("partial", shaders, ModItems.CELESTIUM_CHESTPLATE, Items.NETHERITE_BOOTS, false);
        BufferedImage full = other("full", shaders, ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false);
        BufferedImage elytra = other("elytra", shaders, ModItems.CELESTIUM_ELYTRA_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false);
        BufferedImage again = other("partial-again", shaders, ModItems.CELESTIUM_CHESTPLATE, Items.NETHERITE_BOOTS, false);
        int glow = brighter(partial, full);
        int elytraGlow = brighter(partial, elytra);
        int none = brighter(partial, again);
        // In Complementary the mod adds light, so that the wall around the armor shines too.
        int needed = shaders.startsWith("Complementary") ? 8000 : 400;
        check("full set, " + shaders + ": " + glow + " pixels glow, at least " + needed + " needed", glow >= needed);
        check("full set with elytra, " + shaders + ": " + elytraGlow + " pixels glow, at least " + needed + " needed", elytraGlow >= needed);
        check("without the boots, " + shaders + ": " + none + " pixels glow, at most 100 allowed", none <= 100);
        int burnt = burnt(full);
        check("the armor keeps its colors, " + shaders + ": " + burnt + " pixels are white, at most 800 allowed", burnt <= 800);

        // [1.3] Break protection: a dormant piece (one durability point left) stops glowing, the rest of the set does not.
        int dormantChest = brighter(partial, other("dormant-chest", shaders, ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false,
                Set.of(EquipmentSlot.CHEST)));
        int allDormant = brighter(partial, other("all-dormant", shaders, ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false,
                Set.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)));
        check("dormant chestplate, " + shaders + ": " + dormantChest + " pixels glow, between 100 and 85% of the full set (" + glow + ")",
                dormantChest >= 100 && dormantChest <= glow * 0.85D);
        check("all four pieces dormant, " + shaders + ": " + allDormant + " pixels glow, at most 100 allowed", allDormant <= 100);
    }

    /** The switch in Options, Skin Customization. */
    private void checkOption() {
        BufferedImage partial = other("option-partial", "shaders off", ModItems.CELESTIUM_CHESTPLATE, Items.NETHERITE_BOOTS, false);
        clickOption("option-on");
        BufferedImage off = other("option-off", "shaders off", ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false);
        check("nobody glows when the option is off", brighter(partial, off) <= 100);
        check("the option is saved", savedOption().contains("armorGlow=false"));
        clickOption("option-off");
        BufferedImage on = other("option-on-again", "shaders off", ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, false);
        check("the glow returns when the option is on", brighter(partial, on) >= 400 && savedOption().contains("armorGlow=true"));
    }

    private void clickOption(String name) {
        context.setScreen(() -> new SkinCustomizationScreen(null, Minecraft.getInstance().options));
        context.waitTicks(5);
        GameVersion.takeScreenshot(context, "set-screen-" + name);
        double[] middle = context.computeOnClient(client -> {
            AbstractWidget button = find(GameVersion.screen(client), Component.translatable("options.celestium.armor_glow").getString());
            int scale = client.getWindow().getGuiScale();
            return new double[] {(button.getX() + button.getWidth() / 2.0D) * scale, (button.getY() + button.getHeight() / 2.0D) * scale};
        });
        context.getInput().setCursorPos(middle[0], middle[1]);
        context.waitTicks(2);
        // The attack key is the left mouse button, which has another number since 26.3.
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(2);
        context.setScreen(() -> null);
        context.waitTicks(5);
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

    private static String savedOption() {
        try {
            return Files.readString(FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties"));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void checkOwnPlayer(Consumer<String> commands) {
        context.runOnClient(client -> client.level.getEntity(OTHER_PLAYER).setInvisible(true));
        BufferedImage invisible = other("invisible-partial", "shaders off", ModItems.CELESTIUM_CHESTPLATE, Items.NETHERITE_BOOTS, true);
        BufferedImage invisibleFull = other("invisible-full", "shaders off", ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_BOOTS, true);
        check("invisible players do not glow", brighter(invisible, invisibleFull) <= 100);
        context.runOnClient(client -> client.level.getEntity(OTHER_PLAYER).setPos(0.5D, 80.0D, -60.0D));

        for (String piece : new String[] {"head with celestium:celestium_helmet", "chest with celestium:celestium_chestplate", "legs with celestium:celestium_leggings", "feet with minecraft:netherite_boots"}) {
            commands.accept("item replace entity @a armor." + piece);
        }
        context.waitTicks(20);
        BufferedImage firstPartial = own("own-first-partial", CameraType.FIRST_PERSON);
        BufferedImage thirdPartial = own("own-third-partial", CameraType.THIRD_PERSON_FRONT);
        commands.accept("item replace entity @a armor.feet with celestium:celestium_boots");
        context.waitTicks(20);
        int first = brighter(firstPartial, own("own-first-full", CameraType.FIRST_PERSON));
        int third = brighter(thirdPartial, own("own-third-full", CameraType.THIRD_PERSON_FRONT));
        check("nothing glows in the own first-person view (" + first + " pixels)", first == 0);
        check("the own player glows in third person (" + third + " pixels)", third >= 150);

        commands.accept("clear @a");
        context.runOnClient(client -> {
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.level.getEntity(OTHER_PLAYER).setPos(0.5D, 80.0D, 3.5D);
        });
        context.waitTicks(20);
    }

    private BufferedImage other(String name, String shaders, Item chest, Item boots, boolean invisible) {
        return other(name, shaders, chest, boots, invisible, Set.of());
    }

    private BufferedImage other(String name, String shaders, Item chest, Item boots, boolean invisible, Set<EquipmentSlot> dormant) {
        context.runOnClient(client -> {
            Player other = (Player) client.level.getEntity(OTHER_PLAYER);
            other.setInvisible(invisible);
            other.setItemSlot(EquipmentSlot.HEAD, piece(ModItems.CELESTIUM_HELMET, dormant.contains(EquipmentSlot.HEAD)));
            other.setItemSlot(EquipmentSlot.CHEST, piece(chest, dormant.contains(EquipmentSlot.CHEST)));
            other.setItemSlot(EquipmentSlot.LEGS, piece(ModItems.CELESTIUM_LEGGINGS, dormant.contains(EquipmentSlot.LEGS)));
            other.setItemSlot(EquipmentSlot.FEET, piece(boots, dormant.contains(EquipmentSlot.FEET)));
        });
        context.waitTicks(10);
        return picture(name + "-" + shaders.replaceAll("[^A-Za-z0-9]+", "-"), OTHER_PLAYER);
    }

    private static ItemStack piece(Item item, boolean dormant) {
        ItemStack stack = new ItemStack(item);
        if (dormant) {
            stack.setDamageValue(stack.getMaxDamage() - 1);
        }
        return stack;
    }

    private BufferedImage own(String name, CameraType camera) {
        context.runOnClient(client -> client.options.setCameraType(camera));
        return picture(name, context.computeOnClient(client -> client.player.getId()));
    }

    /** All pictures are taken at the brightest moment of the pulse, which also puts the arms in the same place. */
    private BufferedImage picture(String name, int player) {
        context.runOnClient(client -> client.level.getEntity(player).tickCount = 0);
        context.waitTicks(14);
        try {
            return ImageIO.read(GameVersion.takeScreenshot(context, "set-" + name).toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels that became brighter, in the middle and above the knees, so the boots themselves and the HUD do not count. */
    private static int brighter(BufferedImage before, BufferedImage after) {
        int count = 0;
        for (int y = after.getHeight() / 5; y < after.getHeight() * 0.62D; y++) {
            for (int x = (int) (after.getWidth() * 0.3D); x < after.getWidth() * 0.7D; x++) {
                count += (after.getRGB(x, y) >> 8 & 255) - (before.getRGB(x, y) >> 8 & 255) > 12 ? 1 : 0;
            }
        }
        return count;
    }

    /** White pixels. MakeUp made over 4,000 of them when the textures were less transparent. */
    private static int burnt(BufferedImage picture) {
        int count = 0;
        for (int y = picture.getHeight() / 5; y < picture.getHeight() * 0.62D; y++) {
            for (int x = (int) (picture.getWidth() * 0.3D); x < picture.getWidth() * 0.7D; x++) {
                int color = picture.getRGB(x, y);
                count += Math.min(color >> 16 & 255, Math.min(color >> 8 & 255, color & 255)) > 235 ? 1 : 0;
            }
        }
        return count;
    }

    private void check(String name, boolean passed) {
        System.out.println("SETGLOW " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) {
            failures.add(name);
        }
    }
}
