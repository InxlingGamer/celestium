package net.inklinggamer.celestium.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.advancements.Advancement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.player;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/** Checks what Minecraft updates change without a compile error: loot, recipes, advancement rewards, tool uses and the mouse. */
public final class GameDataClientGameTest implements FabricClientGameTest {
    private static final int WARDEN_KILLS = 10_000;
    /** Optional settings that only repeat the default value, which 26.1 uses for nonsense too. */
    private static final Set<String> HARMLESS_DEFAULTS = Set.of("bonus_rolls", "category");

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;

    private interface PlayerAction {
        void run(ServerPlayer player, ServerLevel level);
    }

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> client.options.pauseOnLostFocus = false);
        try (var world = context.worldBuilder().create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "gamemode survival @a", "fill -8 79 -8 8 79 8 stone", "fill -8 80 -8 8 90 8 air", "tp @a 0.5 80 0.5 0 20");
            context.waitTicks(20);
            checkDataIsUnderstood();
            checkWardenKillCredit();
            checkWardenDrops("no Looting", "", 0.025D);
            checkWardenDrops("Looting III", "[enchantments={looting:3}]", 0.10D);
            checkSmithing();
            checkRewardsForTaking();
            checkToolUses();
            checkBackButtonKeepsCursor();
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("Game data checks failed:\n - " + String.join("\n - ", failures));
        }
    }

    /** Minecraft skips settings it does not know without a message, and they are renamed now and then. A known setting reacts to a nonsense value. */
    private void checkDataIsUnderstood() {
        server.runOnServer(minecraft -> {
            checkSettings(minecraft, "advancement", Advancement.CODEC);
            checkSettings(minecraft, "loot_table", LootTable.DIRECT_CODEC);
            checkSettings(minecraft, "recipe", Recipe.CODEC);
        });
    }

    private <T> void checkSettings(MinecraftServer minecraft, String folder, Codec<T> codec) {
        var ops = minecraft.reloadableRegistries().lookup().createSerializationContext(JsonOps.INSTANCE);
        var files = minecraft.getResourceManager().listResources(folder, id -> id.getPath().endsWith(".json")
                && (id.getNamespace().equals("celestium") || id.getPath().endsWith("entities/warden.json")));
        check("scene: there are files in " + folder, !files.isEmpty());
        files.forEach((id, resource) -> {
            JsonObject file;
            try (var reader = resource.openAsReader()) {
                file = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
            JsonElement meaning = codec.encodeStart(ops, codec.parse(ops, file).getOrThrow()).getOrThrow();
            List<String> ignored = new ArrayList<>();
            findIgnored(file, "", ignored, () -> codec.parse(ops, file).flatMap(value -> codec.encodeStart(ops, value)).result().filter(meaning::equals).isPresent());
            check("Minecraft understands every setting in " + id + " " + ignored, ignored.isEmpty());
        });
    }

    private static void findIgnored(JsonElement element, String path, List<String> ignored, BooleanSupplier meansTheSame) {
        if (element instanceof JsonArray array) {
            for (int index = 0; index < array.size(); index++) {
                findIgnored(array.get(index), path + "/" + index, ignored, meansTheSame);
            }
        } else if (element instanceof JsonObject object) {
            for (String key : List.copyOf(object.keySet())) {
                JsonElement value = object.get(key);
                JsonObject nonsense = new JsonObject();
                nonsense.addProperty("celestium:nonsense", "celestium:nonsense");
                object.add(key, nonsense);
                boolean unnoticed = meansTheSame.getAsBoolean();
                object.add(key, value);
                if (unnoticed && !HARMLESS_DEFAULTS.contains(key)) {
                    ignored.add(path + "/" + key);
                } else {
                    findIgnored(value, path + "/" + key, ignored, meansTheSame);
                }
            }
        }
    }

    private void checkWardenKillCredit() {
        run("advancement revoke @p only celestium:celestium/executioner_of_the_deep", "summon cow 0 80 5 {NoAI:1b}");
        context.waitTicks(5);
        run("execute as @p run damage @e[type=cow,limit=1] 1000 player_attack by @p");
        context.waitTicks(5);
        onServer((player, level) -> check("killing a cow does not count as killing a Warden", !done(player, "executioner_of_the_deep")));
        run("summon warden 0 80 5 {NoAI:1b}");
        context.waitTicks(5);
        run("execute as @p run damage @e[type=warden,limit=1] 100000 player_attack by @p");
        context.waitTicks(5);
        onServer((player, level) -> check("killing a Warden counts", done(player, "executioner_of_the_deep")));
        run("kill @e[type=item]");
        context.waitTicks(30);
    }

    private void checkWardenDrops(String scene, String enchantments, double symbioteChance) {
        run("summon warden 0 80 5 {NoAI:1b,PersistenceRequired:1b}", "item replace entity @p weapon.mainhand with diamond_sword" + enchantments);
        context.waitTicks(5);
        onServer((player, level) -> {
            var source = level.getServer().createCommandSourceStack().withEntity(player).withSuppressedOutput();
            int catalysts = 0;
            int hearts = 0;
            int symbiotes = 0;
            for (int kill = 1; kill <= WARDEN_KILLS; kill++) {
                level.getServer().getCommands().performPrefixedCommand(source, "loot spawn 0 85 0 kill @e[type=warden,limit=1]");
                if (kill % 500 == 0) {
                    catalysts += collect(level, Items.SCULK_CATALYST);
                    hearts += collect(level, ModItems.WARDEN_HEART);
                    symbiotes += collect(level, ModItems.SKULK_VENOM);
                }
            }
            double share = symbiotes / (double) WARDEN_KILLS;
            check("each Warden drops one Heart, " + scene + " (" + hearts + " of " + WARDEN_KILLS + ")", hearts == WARDEN_KILLS);
            check("each Warden drops one Sculk Catalyst, " + scene + " (" + catalysts + ")", catalysts == WARDEN_KILLS);
            check("Symbiotes drop from " + symbioteChance * 100 + "% of Wardens, " + scene + " (" + share * 100 + "%)",
                    Math.abs(share - symbioteChance) < 0.012D);
        });
        run("kill @e[type=warden]", "kill @e[type=item]");
    }

    private void checkSmithing() {
        run("clear @p");
        onServer((player, level) -> {
            long recipes = level.getServer().getRecipeManager().getRecipes().stream()
                    .filter(recipe -> recipe.id().identifier().getNamespace().equals("celestium")).count();
            check("all 16 recipes are loaded (" + recipes + ")", recipes == 16);

            Map<Item, Item> upgrades = new LinkedHashMap<>();
            upgrades.put(Items.NETHERITE_HELMET, ModItems.CELESTIUM_HELMET);
            upgrades.put(Items.NETHERITE_CHESTPLATE, ModItems.CELESTIUM_CHESTPLATE);
            upgrades.put(Items.NETHERITE_LEGGINGS, ModItems.CELESTIUM_LEGGINGS);
            upgrades.put(Items.NETHERITE_BOOTS, ModItems.CELESTIUM_BOOTS);
            upgrades.put(Items.NETHERITE_SWORD, ModItems.CELESTIUM_SWORD);
            upgrades.put(Items.NETHERITE_PICKAXE, ModItems.CELESTIUM_PICKAXE);
            upgrades.put(Items.NETHERITE_AXE, ModItems.CELESTIUM_AXE);
            upgrades.put(Items.NETHERITE_SHOVEL, ModItems.CELESTIUM_SHOVEL);
            upgrades.put(Items.NETHERITE_SPEAR, ModItems.CELESTIUM_SPEAR);
            upgrades.put(Items.NETHERITE_HORSE_ARMOR, ModItems.CELESTIUM_HORSE_ARMOR);
            upgrades.put(Items.NETHERITE_HOE, ModItems.CELESTIUM_HOE);
            upgrades.forEach((netherite, celestium) -> {
                SmithingMenu menu = new SmithingMenu(0, player.getInventory(), ContainerLevelAccess.create(level, new BlockPos(0, 80, 0)));
                menu.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_UPGRADE_TEMPLATE));
                menu.getSlot(1).set(new ItemStack(netherite));
                menu.getSlot(2).set(new ItemStack(ModItems.CELESTIUM));
                ItemStack result = menu.getSlot(3).getItem();
                check("smithing makes " + celestium, result.is(celestium));
                check("Celestium repairs " + celestium, celestium == ModItems.CELESTIUM_HORSE_ARMOR || result.isValidRepairItem(new ItemStack(ModItems.CELESTIUM)));
                check("the result of smithing " + celestium + " is enchanted as documented", result.isEnchanted() || celestium == ModItems.CELESTIUM_HORSE_ARMOR
                        || celestium == ModItems.CELESTIUM_HELMET || celestium == ModItems.CELESTIUM_CHESTPLATE || celestium == ModItems.CELESTIUM_LEGGINGS);
            });
        });
    }

    private void checkRewardsForTaking() {
        for (boolean shiftClick : new boolean[] {false, true}) {
            String way = shiftClick ? "shift-click" : "click";
            run("clear @p", "advancement revoke @p only celestium:celestium/touch_grass", "advancement revoke @p only celestium:celestium/bound_to_the_sky",
                    "experience add @p 250 levels");
            context.waitTicks(5);
            onServer((player, level) -> {
                ContainerLevelAccess access = ContainerLevelAccess.create(level, new BlockPos(0, 80, 0));
                check("scene: Touch Grass is not done yet, " + way, !done(player, "touch_grass"));
                SmithingMenu smithing = new SmithingMenu(0, player.getInventory(), access);
                smithing.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_UPGRADE_TEMPLATE));
                smithing.getSlot(1).set(new ItemStack(Items.NETHERITE_HOE));
                smithing.getSlot(2).set(new ItemStack(ModItems.CELESTIUM));
                take(player, smithing, 3, shiftClick);
                check("taking the smithed hoe completes Touch Grass, " + way, done(player, "touch_grass"));

                AnvilMenu anvil = new AnvilMenu(0, player.getInventory(), access);
                anvil.getSlot(0).set(new ItemStack(ModItems.CELESTIUM_CHESTPLATE));
                anvil.getSlot(1).set(new ItemStack(Items.ELYTRA));
                check("scene: the anvil fuses the chestplate, " + way, anvil.getSlot(2).getItem().is(ModItems.CELESTIUM_ELYTRA_CHESTPLATE));
                take(player, anvil, 2, shiftClick);
                check("taking the fused chestplate completes Bound to the Sky, " + way, done(player, "bound_to_the_sky"));
            });
            context.waitTicks(10);
            onServer((player, level) -> check("Touch Grass gives back one Heavy Core, " + way,
                    player.getInventory().countItem(Items.HEAVY_CORE) == 1));
        }
    }

    private static void take(ServerPlayer player, AbstractContainerMenu menu, int slot, boolean shiftClick) {
        if (shiftClick) {
            menu.quickMoveStack(player, slot);
        } else {
            menu.getSlot(slot).onTake(player, menu.getSlot(slot).remove(1));
        }
    }

    private static boolean done(ServerPlayer player, String advancement) {
        var holder = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("celestium", "celestium/" + advancement));
        return player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    private void checkToolUses() {
        run("setblock 3 79 3 dirt", "setblock 3 79 4 grass_block", "setblock 3 80 5 oak_log", "setblock 3 79 1 farmland", "setblock 3 80 1 wheat[age=7]");
        context.waitTicks(5);
        onServer((player, level) -> {
            player.snapTo(2.5D, 80.0D, 3.5D);
            checkUse(player, level, ModItems.CELESTIUM_HOE, new BlockPos(3, 79, 3), Blocks.FARMLAND, "the hoe tills dirt");
            checkUse(player, level, ModItems.CELESTIUM_SHOVEL, new BlockPos(3, 79, 4), Blocks.DIRT_PATH, "the shovel makes a path");
            checkUse(player, level, ModItems.CELESTIUM_AXE, new BlockPos(3, 80, 5), Blocks.STRIPPED_OAK_LOG, "the axe strips a log");
            checkUse(player, level, ModItems.CELESTIUM_HOE, new BlockPos(3, 80, 1), Blocks.WHEAT, "the hoe replants wheat");
            check("the hoe harvested the wheat", level.getBlockState(new BlockPos(3, 80, 1)).equals(Blocks.WHEAT.defaultBlockState())
                    && collect(level, Items.WHEAT) == 1);
        });
    }

    private void checkUse(ServerPlayer player, ServerLevel level, Item tool, BlockPos pos, Block expected, String name) {
        ItemStack stack = new ItemStack(tool);
        player.setItemSlot(EquipmentSlot.MAINHAND, stack);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0.0D, 0.5D, 0.0D), Direction.UP, pos, false));
        check(name + " (" + level.getBlockState(pos) + ")", level.getBlockState(pos).is(expected));
    }

    private void checkBackButtonKeepsCursor() {
        run("item replace entity @p armor.legs with celestium:celestium_leggings");
        context.waitTicks(5);
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(5);
        context.clickScreenButton("button.celestium.celestium_portable_crafting");
        context.waitForScreen(CraftingScreen.class);
        double[] target = context.computeOnClient(client -> {
            AbstractWidget button = GameVersion.screen(client).children().stream()
                    .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                    .filter(widget -> widget.getMessage().equals(Component.translatable("button.celestium.celestium_return_to_inventory")))
                    .findFirst().orElseThrow();
            var window = client.getWindow();
            return new double[] {
                    (button.getX() + button.getWidth() / 2.0D) * window.getScreenWidth() / window.getGuiScaledWidth(),
                    (button.getY() + button.getHeight() / 2.0D) * window.getScreenHeight() / window.getGuiScaledHeight()};
        });
        context.getInput().setCursorPos(target[0], target[1]);
        context.waitTicks(2);
        double[] before = cursor();
        // CelestiumLeggingsClient calculates the position this way on Minecraft 26.4, where the exact one is private.
        check("the mouse position can be calculated exactly", context.computeOnClient(client -> {
            var window = client.getWindow();
            double x = before[0] * window.getScreenWidth() / window.getGuiScaledWidth();
            double y = before[1] * window.getScreenHeight() / window.getGuiScaledHeight();
            return Math.abs(x - (double) read(MouseHandler.class, client.mouseHandler, "xpos")) < 0.01D
                    && Math.abs(y - (double) read(MouseHandler.class, client.mouseHandler, "ypos")) < 0.01D;
        }));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitForScreen(InventoryScreen.class);
        context.waitTicks(5);
        double[] after = cursor();
        context.setScreen(() -> null);
        if (readsDesktopMouse()) {
            System.out.println("GAMEDATA not tested here: this Minecraft version reads the real mouse when a screen opens, and the test tool may not move it");
            return;
        }
        check("the mouse stays put when going back to the inventory (" + before[0] + ", " + before[1] + " to " + after[0] + ", " + after[1] + ")",
                before[0] > 1.0D && Math.abs(before[0] - after[0]) < 1.0D && Math.abs(before[1] - after[1]) < 1.0D);
    }

    private static boolean readsDesktopMouse() {
        return Arrays.stream(MouseHandler.class.getMethods()).anyMatch(method -> method.getName().equals("resyncMousePosition"));
    }

    private double[] cursor() {
        return context.computeOnClient(client -> new double[] {
                client.mouseHandler.getScaledXPos(client.getWindow()), client.mouseHandler.getScaledYPos(client.getWindow())});
    }

    /** Counts and removes dropped items of one type. */
    private static int collect(ServerLevel level, Item item) {
        List<ItemEntity> drops = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ItemEntity drop && drop.isAlive() && drop.getItem().is(item)) {
                drops.add(drop);
            }
        }
        int count = drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum();
        drops.forEach(Entity::discard);
        return count;
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }

    private void onServer(PlayerAction action) {
        server.runOnServer(minecraft -> action.run(player(minecraft), minecraft.overworld()));
    }

    private void check(String name, boolean passed) {
        System.out.println("GAMEDATA " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) {
            failures.add(name);
        }
    }
}
