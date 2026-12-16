package net.inklinggamer.celestium.item;

import com.mojang.serialization.JsonOps;
import java.lang.reflect.Field;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Real client, integrated-server and dedicated-server checks in disposable test worlds. */
public final class NameStyleClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runOnServer(server -> verifyAnvil(server, server.getPlayerList().getPlayers().getFirst()));
            context.runOnClient(client -> {
                AnvilMenu menu = new AnvilMenu(0, client.player.getInventory());
                GameVersion.setScreen(client, new AnvilScreen(menu, client.player.getInventory(), Component.literal("Repair & Name")));
                menu.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_SWORD));
                menu.broadcastChanges();
                check(field((AnvilScreen) GameVersion.screen(client)).getValue().equals("Celestium Sword"), "clean default edit box");
                check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "opening UI is free");
            });
            context.waitTicks(3);
            screenshot(context, "anvil-default-clean");
            hoverSlot(context, 0);
            screenshot(context, "anvil-default-purple-tooltip");
            context.runOnClient(client -> {
                AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
                field(screen).setValue("Star Blade");
                var result = screen.getMenu().getSlot(2).getItem();
                check(result.getHoverName().getString().equals("Star Blade"), "UI rename output");
                check(result.getStyledHoverName().getStyle().isItalic(), "vanilla custom-name italics");
                assertColor(result, 0xFF55FF);
            });
            context.waitTicks(3);
            screenshot(context, "anvil-renamed-clean");
            hoverSlot(context, 2);
            screenshot(context, "anvil-renamed-purple-tooltip");
            context.runOnClient(client -> {
                AnvilMenu menu = ((AnvilScreen) GameVersion.screen(client)).getMenu();
                menu.getSlot(3).set(menu.getSlot(2).getItem().copy());
                menu.broadcastChanges();
            });
            hoverSlot(context, 3);
            screenshot(context, "inventory-renamed-purple-tooltip");
            context.runOnClient(client -> {
                AnvilMenu menu = ((AnvilScreen) GameVersion.screen(client)).getMenu();
                menu.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_UPGRADE_TEMPLATE));
                menu.broadcastChanges();
            });
            hoverSlot(context, 0);
            screenshot(context, "template-default-two-colors");
            context.runOnClient(client -> field((AnvilScreen) GameVersion.screen(client)).setValue("Golden Upgrade"));
            hoverSlot(context, 2);
            screenshot(context, "template-renamed-yellow");
            context.runOnClient(client -> {
                AnvilMenu menu = ((AnvilScreen) GameVersion.screen(client)).getMenu();
                menu.getSlot(0).set(new ItemStack(ModItems.WARDEN_HEART));
                menu.broadcastChanges();
                field((AnvilScreen) GameVersion.screen(client)).setValue("Deep Heart");
            });
            hoverSlot(context, 2);
            screenshot(context, "material-renamed-aqua");
            context.runOnClient(client -> GameVersion.setScreen(client, null));
        }
        Properties options = new Properties();
        options.setProperty("online-mode", "false");
        options.setProperty("server-port", "0");
        try (var dedicated = context.worldBuilder().createServer(options)) {
            dedicated.runOnServer(server -> {
                assertColor(new ItemStack(ModItems.CELESTIUM_SWORD), 0xFF55FF);
                check(!new ItemStack(ModItems.CELESTIUM_HELMET).getHoverName().getString().contains("§"), "dedicated clean name");
                System.out.println("Celestium name styling dedicated-server startup passed.");
            });
        }
        context.setScreen(TitleScreen::new);
    }

    private static void verifyAnvil(MinecraftServer server, Player player) {
        for (var item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals("celestium")) continue;
            ItemStack input = new ItemStack(item);
            check(!input.getHoverName().getString().contains("§"), "clean default " + id);
            AnvilMenu menu = new AnvilMenu(0, player.getInventory());
            menu.getSlot(0).set(input);
            menu.setItemName("");
            check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "untouched default " + id);
            menu.setItemName("First Name");
            ItemStack renamed = menu.getSlot(2).getItem().copy();
            check(!renamed.isEmpty() && menu.getCost() == 1, "rename cost " + id);
            check(renamed.get(DataComponents.CUSTOM_NAME).getString().equals("First Name"), "plain stored custom name");
            check(renamed.get(DataComponents.CUSTOM_NAME).getStyle().getColor() == null, "display does not mutate component");
            int color = id.getPath().equals("warden_heart") || id.getPath().equals("skulk_venom") ? 0x55FFFF
                    : id.getPath().equals("celestium_upgrade_template") ? 0xFFFF55 : 0xFF55FF;
            assertColor(renamed, color);
            var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            var saved = ItemStack.CODEC.encodeStart(ops, renamed).getOrThrow();
            ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
            check(loaded.getHoverName().getString().equals("First Name"), "save/reload text");
            assertColor(loaded, color);
            menu.getSlot(0).set(loaded);
            menu.setItemName("First Name");
            menu.createResult();
            check(menu.getCost() == 0 && menu.getSlot(2).getItem().isEmpty(), "unchanged custom name is free");
            menu.setItemName("Second Name");
            assertColor(menu.getSlot(2).getItem(), color);
            menu.setItemName("");
            ItemStack cleared = menu.getSlot(2).getItem();
            check(!cleared.has(DataComponents.CUSTOM_NAME), "clear custom name");
            if (!id.getPath().equals("celestium_upgrade_template")) assertColor(cleared, color);
        }
        ItemStack template = new ItemStack(ModItems.CELESTIUM_UPGRADE_TEMPLATE);
        check(template.getHoverName().getString().equals("Celestium Upgrade"), "template default text");
        GameVersion.visitText(template.getHoverName(), (style, text) -> {
            if (text.equals("Celestium")) check(style.getColor().getValue() == 0xFF55FF, "template purple segment");
            if (text.equals("Upgrade")) check(style.getColor().getValue() == 0xFFFF55, "template yellow segment");
        });
        ItemStack sword = new ItemStack(ModItems.CELESTIUM_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("§dOld §aBlade"));
        check(sword.getHoverName().getString().equals("Old Blade"), "legacy saved name clean");
        check(sword.get(DataComponents.CUSTOM_NAME).getString().equals("§dOld §aBlade"), "legacy storage unchanged");
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Star Blade"));
        sword.setDamageValue(100);
        AnvilMenu repair = new AnvilMenu(0, player.getInventory());
        repair.getSlot(0).set(sword);
        repair.setItemName("Star Blade");
        repair.getSlot(1).set(new ItemStack(ModItems.CELESTIUM_SWORD));
        repair.createResult();
        check(!repair.getSlot(2).getItem().isEmpty() && repair.getSlot(2).getItem().getDamageValue() < 100, "repair output");
        assertColor(repair.getSlot(2).getItem(), 0xFF55FF);
        var sharpness = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(sharpness, 1);
        repair.getSlot(1).set(book);
        repair.createResult();
        check(!repair.getSlot(2).getItem().isEmpty(), "enchant output");
        check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharpness, repair.getSlot(2).getItem()) == 1, "enchantment applied");
        assertColor(repair.getSlot(2).getItem(), 0xFF55FF);
        for (boolean reverse : new boolean[]{false, true}) {
            AnvilMenu elytra = new AnvilMenu(0, player.getInventory());
            ItemStack chest = new ItemStack(ModItems.CELESTIUM_CHESTPLATE);
            chest.set(DataComponents.CUSTOM_NAME, Component.literal("Sky Armor"));
            elytra.getSlot(reverse ? 1 : 0).set(chest);
            elytra.getSlot(reverse ? 0 : 1).set(new ItemStack(Items.ELYTRA));
            elytra.createResult();
            check(elytra.getSlot(2).getItem().is(ModItems.CELESTIUM_ELYTRA_CHESTPLATE) && elytra.getCost() == 200, "elytra operation");
            check(elytra.getSlot(2).getItem().getHoverName().getString().equals("Sky Armor"), "elytra custom name retained");
            assertColor(elytra.getSlot(2).getItem(), 0xFF55FF);
        }
        ItemStack vanilla = new ItemStack(Items.DIAMOND_SWORD);
        vanilla.set(DataComponents.CUSTOM_NAME, Component.literal("Vanilla"));
        check(vanilla.getHoverName().getStyle().getColor() == null, "vanilla custom name unaffected");
        System.out.println("Celestium anvil runtime, name colors and save/reload checks passed.");
    }

    private static void assertColor(ItemStack stack, int color) {
        check(stack.getHoverName().getStyle().getColor() != null && stack.getHoverName().getStyle().getColor().getValue() == color, "assigned name color");
    }
    private static EditBox field(AnvilScreen screen) {
        try {
            Field field = AnvilScreen.class.getDeclaredField("name");
            field.setAccessible(true);
            return (EditBox) field.get(screen);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void screenshot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(
                FabricLoader.getInstance().getGameDir().resolve("screenshots/name-style")));
    }
    private static void hoverSlot(ClientGameTestContext context, int index) {
        double[] position = context.computeOnClient(client -> {
            AnvilScreen screen = (AnvilScreen) GameVersion.screen(client);
            var slot = screen.getMenu().getSlot(index);
            var window = client.getWindow();
            return new double[]{((screen.width - 176) / 2.0 + slot.x + 8) * window.getWidth() / screen.width,
                    ((screen.height - 166) / 2.0 + slot.y + 8) * window.getHeight() / screen.height};
        });
        context.getInput().setCursorPos(position[0], position[1]);
        context.waitTicks(3);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
