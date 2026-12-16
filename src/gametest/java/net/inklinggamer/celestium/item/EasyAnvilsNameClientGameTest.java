package net.inklinggamer.celestium.item;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Field;
import java.util.Properties;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Uses reflection so the test source set can compile with and without optional compatibility mods. */
public final class EasyAnvilsNameClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!FabricLoader.getInstance().isModLoaded("easyanvils")) return;
        boolean reproduce = Boolean.getBoolean("celestium.easyAnvilsReproduce");
        try (var world = context.worldBuilder().create()) {
            context.runOnClient(client -> {
                AnvilMenu menu = newMenu(client.player.getInventory());
                AnvilScreen screen = newScreen(menu, client.player.getInventory());
                GameVersion.setScreen(client, screen);
                menu.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_PICKAXE));
                menu.broadcastChanges();
                String value = editBox(screen).getValue();
                if (reproduce) {
                    check(value.equals("§dCelestium Pickaxe§r"), "exact reported formatting-code text reproduced: " + value);
                    System.out.println("Reproduced Easy Anvils rename field: " + value);
                } else {
                    check(value.equals("Celestium Pickaxe"), "clean Easy Anvils rename field: " + value);
                }
            });
            context.waitTicks(3);
            screenshot(context, reproduce ? "easy-anvils-before" : "easy-anvils-after");
            if (!reproduce) {
                world.getServer().runOnServer(server -> verifyMenus(server, server.getPlayerList().getPlayers().getFirst()));
                verifyScreen(context);
            }
            context.runOnClient(client -> GameVersion.setScreen(client, null));
        }
        if (!reproduce) {
            Properties properties = new Properties();
            properties.setProperty("online-mode", "false");
            properties.setProperty("server-port", "0");
            try (var dedicated = context.worldBuilder().createServer(properties)) {
                dedicated.runOnServer(server -> {
                    var player = new ServerPlayer(server, server.overworld(),
                            new GameProfile(UUID.randomUUID(), "AnvilTest"), ClientInformation.createDefault());
                    verifyMenus(server, player);
                    System.out.println("Easy Anvils dedicated-server naming checks passed.");
                });
            }
        }
        context.setScreen(TitleScreen::new);
    }

    private static void verifyScreen(ClientGameTestContext context) {
        context.runOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            check(screen.getMenu().getCost() == 0 && screen.getMenu().getSlot(2).getItem().isEmpty(), "untouched default stays free");
        });
        hover(context, 0);
        screenshot(context, "easy-anvils-default-pickaxe-purple");
        for (var item : new net.minecraft.world.item.Item[]{ModItems.CELESTIUM_PICKAXE, ModItems.CELESTIUM_UPGRADE_TEMPLATE, ModItems.WARDEN_HEART}) {
            context.runOnClient(client -> {
                AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
                screen.getMenu().getSlot(0).set(new ItemStack(item));
                screen.getMenu().broadcastChanges();
                check(!editBox(screen).getValue().contains("§"), "clean default field");
            });
            hover(context, 0);
            screenshot(context, "easy-anvils-default-" + BuiltInRegistries.ITEM.getKey(item).getPath());
            context.runOnClient(client -> {
                AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
                editBox(screen).setValue("Renamed " + BuiltInRegistries.ITEM.getKey(item).getPath());
                ItemStack result = screen.getMenu().getSlot(2).getItem();
                check(!result.isEmpty(), "real screen produces rename output");
                check(!editBox(screen).getValue().contains("§"), "clean renamed field");
                check(result.getStyledHoverName().getStyle().isItalic(), "custom-name italics");
                assertColor(result);
            });
            hover(context, 2);
            screenshot(context, "easy-anvils-renamed-" + BuiltInRegistries.ITEM.getKey(item).getPath());
        }
        context.runOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            ItemStack old = new ItemStack(ModItems.CELESTIUM_PICKAXE);
            old.set(DataComponents.CUSTOM_NAME, Component.literal("§dOld Pickaxe§r"));
            screen.getMenu().getSlot(0).set(old);
            screen.getMenu().broadcastChanges();
            check(editBox(screen).getValue().equals("Old Pickaxe"), "old saved custom name clean");
            check(screen.getMenu().getCost() == 0 && screen.getMenu().getSlot(2).getItem().isEmpty(), "old name unchanged and free");
            // Mimic pasted formatting input and check that the submitted/stored name remains plain.
            editBox(screen).setValue("§aNew Pickaxe§r");
            ItemStack result = screen.getMenu().getSlot(2).getItem();
            check(result.get(DataComponents.CUSTOM_NAME).getString().equals("New Pickaxe"), "clean submitted name");
            screen.getMenu().getSlot(0).set(result.copy());
            screen.getMenu().broadcastChanges();
            check(editBox(screen).getValue().equals("New Pickaxe"), "reinsert renamed item clean");
            editBox(screen).setValue("Final Pickaxe");
            screen.getMenu().getSlot(3).set(screen.getMenu().getSlot(2).getItem().copy());
            screen.getMenu().broadcastChanges();
        });
        hover(context, 3);
        screenshot(context, "easy-anvils-inventory-renamed-pickaxe-purple");
        context.runOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            var legacyId = net.minecraft.resources.Identifier.fromNamespaceAndPath(
                    net.inklinggamer.celestium.migration.LegacyContentBridge.LEGACY_MOD_ID, "celestium_pickaxe");
            screen.getMenu().getSlot(0).set(new ItemStack(BuiltInRegistries.ITEM.getValue(legacyId)));
            screen.getMenu().broadcastChanges();
            check(editBox(screen).getValue().equals("Celestium Pickaxe"), "legacy identity edit field clean");
        });
        hover(context, 0);
        screenshot(context, "easy-anvils-legacy-pickaxe-purple");
        context.runOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            ItemStack vanilla = new ItemStack(Items.DIAMOND_PICKAXE);
            vanilla.set(DataComponents.CUSTOM_NAME, Component.literal("Vanilla").withStyle(net.minecraft.ChatFormatting.RED));
            screen.getMenu().getSlot(0).set(vanilla);
            screen.getMenu().broadcastChanges();
            check(editBox(screen).getValue().contains("§c"), "other items retain Easy Anvils formatting");
        });
        System.out.println("Easy Anvils screen, legacy names and colored tooltip checks passed.");
    }

    private static void verifyMenus(MinecraftServer server, ServerPlayer player) {
        try {
            Object holder = Class.forName("fuzs.easyanvils.common.EasyAnvils").getField("CONFIG").get(null);
            Class<?> configClass = Class.forName("fuzs.easyanvils.common.config.ServerConfig");
            Object config = Class.forName("fuzs.puzzleslib.common.api.config.v3.ConfigHolder").getMethod("get", Class.class)
                    .invoke(holder, configClass);
            Object costs = configClass.getField("costs").get(config);
            Field freeRenames = costs.getClass().getField("freeRenames");
            Object configuredFreeRenames = freeRenames.get(costs);
            try {
                // Exercise configured free renames and paid renames without changing any config files.
                for (String policy : new String[]{"ALL_ITEMS", "NEVER"}) {
                    freeRenames.set(costs, freeRenames.getType().getField(policy).get(null));
                    int expectedRenameCost = policy.equals("NEVER") ? 1 : 0;
                    int count = 0;
                    for (var item : BuiltInRegistries.ITEM) {
                        ItemStack input = new ItemStack(item);
                        if (!CelestiumNameStyle.appliesTo(input)) continue;
                        count++;
                        AnvilMenu menu = newMenu(player.getInventory());
                        menu.getSlot(0).set(input);
                        menu.setItemName("");
                        menu.createResult();
                        check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "untouched default " + item);
                        menu.setItemName("First Name");
                        ItemStack renamed = menu.getSlot(2).getItem().copy();
                        check(!renamed.isEmpty() && menu.getCost() == expectedRenameCost, "configured rename cost " + item + " " + policy);
                        assertColor(renamed);
                        check(renamed.get(DataComponents.CUSTOM_NAME).getStyle().getColor() == null, "plain stored custom component");
                        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                        ItemStack loaded = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, renamed).getOrThrow()).getOrThrow();
                        assertColor(loaded);
                        check(loaded.getHoverName().getString().equals("First Name"), "save/load text");
                        menu.getSlot(0).set(loaded);
                        menu.setItemName("First Name");
                        menu.createResult();
                        check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "unchanged custom name is free " + item);
                        menu.setItemName("Second Name");
                        check(menu.getCost() == expectedRenameCost, "second rename cost");
                        assertColor(menu.getSlot(2).getItem());
                        menu.setItemName("");
                        check(!menu.getSlot(2).getItem().isEmpty() && !menu.getSlot(2).getItem().has(DataComponents.CUSTOM_NAME), "clear custom name");
                    }
                    check(count == 34, "all 17 canonical and 17 legacy identities covered: " + count);
                }
            } finally { freeRenames.set(costs, configuredFreeRenames); }
            ItemStack pickaxe = new ItemStack(ModItems.CELESTIUM_PICKAXE);
            pickaxe.set(DataComponents.CUSTOM_NAME, Component.literal("§dSaved Pickaxe§r"));
            AnvilMenu menu = newMenu(player.getInventory());
            menu.getSlot(0).set(pickaxe);
            menu.setItemName("Saved Pickaxe");
            menu.createResult();
            check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "legacy formatting not a rename");
            pickaxe.set(DataComponents.CUSTOM_NAME, Component.literal("Mining Tool"));
            pickaxe.setDamageValue(100);
            menu.getSlot(0).set(pickaxe);
            menu.setItemName("Mining Tool");
            menu.getSlot(1).set(new ItemStack(ModItems.CELESTIUM_PICKAXE));
            menu.createResult();
            check(!menu.getSlot(2).getItem().isEmpty() && menu.getSlot(2).getItem().getDamageValue() < 100, "repair output");
            assertColor(menu.getSlot(2).getItem());
            var efficiency = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            book.enchant(efficiency, 1);
            menu.getSlot(1).set(book);
            menu.createResult();
            check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(efficiency, menu.getSlot(2).getItem()) == 1,
                    "enchantment applied");
            assertColor(menu.getSlot(2).getItem());
            System.out.println("Easy Anvils 34 item identities, free/paid costs, repeated/cleared names, repair/enchant and save/load passed.");
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void assertColor(ItemStack stack) {
        check(!stack.isEmpty(), "name output present");
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        int color = path.equals("warden_heart") || path.equals("skulk_venom") ? 0x55FFFF
                : path.equals("celestium_upgrade_template") ? 0xFFFF55 : 0xFF55FF;
        check(stack.getHoverName().getStyle().getColor().getValue() == color, "assigned custom name color");
    }
    private static void hover(ClientGameTestContext context, int slotIndex) {
        double[] position = context.computeOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            var slot = screen.getMenu().getSlot(slotIndex);
            var window = client.getWindow();
            return new double[]{((screen.width - 176) / 2.0 + slot.x + 8) * window.getWidth() / screen.width,
                    ((screen.height - 166) / 2.0 + slot.y + 8) * window.getHeight() / screen.height};
        });
        context.getInput().setCursorPos(position[0], position[1]);
        context.waitTicks(3);
    }

    static AnvilMenu newMenu(Inventory inventory) {
        try {
            return (AnvilMenu) Class.forName("fuzs.easyanvils.fabric.world.inventory.FabricAnvilMenu")
                    .getConstructor(int.class, Inventory.class).newInstance(0, inventory);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static AnvilScreen newScreen(AnvilMenu menu, Inventory inventory) {
        try {
            return (AnvilScreen) Class.forName("fuzs.easyanvils.common.client.gui.screens.inventory.ModAnvilScreen")
                    .getConstructor(AnvilMenu.class, Inventory.class, Component.class)
                    .newInstance(menu, inventory, Component.literal("Repair & Name"));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static EditBox editBox(AnvilScreen screen) {
        try {
            Field field = AnvilScreen.class.getDeclaredField("name");
            field.setAccessible(true);
            return (EditBox) field.get(screen);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static void screenshot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(
                FabricLoader.getInstance().getGameDir().resolve("screenshots/easy-anvils-name")));
    }
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
