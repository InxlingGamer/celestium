package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.util.SwitchSound;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.player;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/** The tooltips, the key for Fortune and Silk Touch, the sounds of all switches, and the advancements for abilities. */
public final class ControlsAndAdvancementsClientGameTest implements FabricClientGameTest {
    private static final List<String> HINT = List.of("Hold Shift for information", "on Celestium abilities");
    private static final String MODE_KEY = "key.celestium.pickaxe_enchant_mode";
    /** Every item with abilities, and how many lines of controls it has. */
    private static final Map<Item, Integer> ITEMS = Map.ofEntries(
            Map.entry(ModItems.CELESTIUM_HELMET, 2), Map.entry(ModItems.CELESTIUM_CHESTPLATE, 0), Map.entry(ModItems.CELESTIUM_ELYTRA_CHESTPLATE, 1),
            Map.entry(ModItems.CELESTIUM_LEGGINGS, 3), Map.entry(ModItems.CELESTIUM_BOOTS, 2), Map.entry(ModItems.CELESTIUM_HORSE_ARMOR, 0),
            Map.entry(ModItems.CELESTIUM_SWORD, 0), Map.entry(ModItems.CELESTIUM_AXE, 1), Map.entry(ModItems.CELESTIUM_SPEAR, 0),
            Map.entry(ModItems.CELESTIUM_PICKAXE, 3), Map.entry(ModItems.CELESTIUM_SHOVEL, 3), Map.entry(ModItems.CELESTIUM_HOE, 1),
            Map.entry(ModItems.SKULK_VENOM, 0));
    private static final List<String> NEW_ADVANCEMENTS = List.of("x_marks_the_chamber", "seeing_red", "motherlode", "who_needs_ladders",
            "sounding_the_depths", "frequent_flyer");
    private static final List<String> ADVANCEMENTS = List.of("root", "executioner_of_the_deep", "a_strange_energy", "beyond_netherite",
            "bound_to_the_sky", "fully_ascended", "touch_grass", "x_marks_the_chamber", "seeing_red", "motherlode", "who_needs_ladders", "sounding_the_depths", "frequent_flyer");

    private final List<String> failures = new ArrayList<>();
    private final List<Float> chimes = new CopyOnWriteArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(6);
            GameVersion.onSound(client, sound -> {
                if (sound.getIdentifier().getPath().equals("block.amethyst_block.chime")) {
                    chimes.add(sound.getPitch());
                }
            });
        });
        context.getInput().resizeWindow(854, 480);

        try (var world = context.worldBuilder().create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamemode survival @a", "effect give @a resistance infinite 4 true",
                    "fill -20 79 -20 20 79 20 stone", "tp @a 0.5 80 0.5 0 -30");
            context.waitTicks(40);
            checkTooltips();
            checkModeKey();
            checkSwitchSounds();
            checkAdvancementPage();
            checkRage();
            checkVein();
            checkClimb();
            slam();
            check("a slam without a Trial Chamber gives no advancement", !done("x_marks_the_chamber"));
        }
        // Trial Chambers exist only in a normal world.
        try (var world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> settings.setSeed("celestium")).create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "gamemode survival @a", "forceload add -3 -3 3 3");
            context.waitTicks(60);
            run("fill -3 249 -3 3 249 3 stone", "tp @a 0.5 250 0.5 0 90");
            context.waitTicks(40);
            check("scene: the player stands on the platform", server.computeOnServer(minecraft -> player(minecraft).onGround() && player(minecraft).getY() == 250.0D));
            slam();
            check("finding a Trial Chamber with the slam gives X Marks the Chamber", done("x_marks_the_chamber"));
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("Controls or advancements are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private void checkTooltips() {
        for (Map.Entry<Item, Integer> entry : ITEMS.entrySet()) {
            String name = BuiltInRegistries.ITEM.getKey(entry.getKey()).getPath();
            List<String> plain = tooltip(entry.getKey());
            context.getInput().holdShift();
            context.waitTick();
            List<String> shift = tooltip(entry.getKey());
            context.getInput().releaseShift();
            context.waitTick();
            // Lines about the modes of the two tools, the third ability line of the axe and the shovel, and the old texts about the Symbiote.
            int extra = entry.getKey() == ModItems.CELESTIUM_PICKAXE ? 2 : entry.getKey() == ModItems.CELESTIUM_AXE ? 1 : entry.getKey() == ModItems.CELESTIUM_SHOVEL ? 2 : entry.getKey() == ModItems.SKULK_VENOM ? 3 : 0;
            int added = 2 + entry.getValue() + extra;
            check(name + " shows only the hint without Shift: " + plain, plain.subList(1, 3).equals(HINT) && plain.size() == shift.size() - added + 2);
            check(name + " shows " + added + " lines with Shift: " + shift, !shift.contains(HINT.getFirst())
                    && shift.subList(added + 1, shift.size()).equals(plain.subList(3, plain.size())) && !shift.get(1).isBlank() && !shift.get(2).isBlank());
            check(name + " has a text for every line", (plain + "" + shift).matches("(?s)(?!.*(tooltip\\.celestium|key\\.|%s)).*"));
            int widest = context.computeOnClient(client -> Stream.concat(plain.stream(), shift.stream()).mapToInt(client.font::width).max().orElse(0));
            check(name + " fits on the screen: " + widest + " wide", widest <= 300);
        }
        check("materials have no such lines", tooltip(ModItems.CELESTIUM).stream().noneMatch(line -> line.contains("Shift")));

        run("item replace entity @p hotbar.0 with celestium:celestium_pickaxe");
        int slot = 0;
        for (Item item : List.of(ModItems.CELESTIUM_HELMET, ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_ELYTRA_CHESTPLATE, ModItems.CELESTIUM_LEGGINGS,
                ModItems.CELESTIUM_BOOTS, ModItems.CELESTIUM_HORSE_ARMOR, ModItems.CELESTIUM_SWORD, ModItems.CELESTIUM_AXE, ModItems.CELESTIUM_SPEAR,
                ModItems.CELESTIUM_PICKAXE, ModItems.CELESTIUM_SHOVEL, ModItems.CELESTIUM_HOE, ModItems.SKULK_VENOM)) {
            run("item replace entity @p inventory." + slot++ + " with " + BuiltInRegistries.ITEM.getKey(item));
        }
        context.waitTicks(5);
        context.runOnClient(GameVersion::clearToasts);
        openInventory();
        context.getInput().setCursorPos(2, 2);
        context.waitTicks(3);
        GameVersion.takeScreenshot(context, "controls-tooltip-none");
        for (int index = 0; index < slot; index++) {
            hover(9 + index, false);
            GameVersion.takeScreenshot(context, "controls-tooltip-" + index);
            context.getInput().holdShift();
            context.waitTicks(2);
            GameVersion.takeScreenshot(context, "controls-tooltip-" + index + "-shift");
            context.getInput().releaseShift();
        }
        closeScreen();
        run("clear @p");
    }

    private List<String> tooltip(Item item) {
        return context.computeOnClient(client -> Screen.getTooltipFromItem(client, new ItemStack(item)).stream().map(Component::getString).collect(Collectors.toList()));
    }

    /** Menu slot 36 is the first slot of the hotbar, slot 37 holds another item. */
    private void checkModeKey() {
        run("item replace entity @p hotbar.0 with celestium:celestium_pickaxe", "item replace entity @p hotbar.1 with celestium:celestium_shovel");
        context.waitTicks(5);
        press("key.keyboard.v");
        check("the key does nothing outside the inventory", !silk() && chimes().isEmpty());

        openInventory();
        hover(36, false);
        context.getInput().holdShift();
        context.waitTicks(10);
        context.getInput().releaseShift();
        context.waitTicks(5);
        check("Shift does not switch the pickaxe any more", !silk() && chimes().isEmpty());
        press("key.keyboard.v");
        check("the key switches to Silk Touch with the high chime", silk() && chimes().equals(List.of(SwitchSound.ON_PITCH)));
        press("key.keyboard.v");
        check("the key switches back to Fortune with the low chime", !silk() && chimes().equals(List.of(SwitchSound.OFF_PITCH)));

        KeyEvent repeated = GameVersion.repeatedKey(InputConstants.KEY_V);
        for (int i = 0; i < 5; i++) {
            context.runOnClient(client -> GameVersion.screen(client).keyPressed(repeated));
            context.waitTicks(2);
        }
        check("a held key switches only once", silk() && chimes().size() == 1);
        press("key.keyboard.v");
        chimes();
        boolean before = silk();
        hover(37, false);
        press("key.keyboard.v");
        check("the key does nothing over another item", silk() == before && chimes().isEmpty());

        setModeKey("key.keyboard.b");
        hover(36, false);
        press("key.keyboard.v");
        boolean oldKey = silk() != before;
        press("key.keyboard.b");
        check("a key chosen in Controls replaces V", !oldKey && silk() != before && chimes().size() == 1);
        context.getInput().holdShift();
        context.waitTick();
        check("the tooltip names the chosen key", tooltip(ModItems.CELESTIUM_PICKAXE).stream().anyMatch(line -> line.startsWith("B over it")));
        context.getInput().releaseShift();
        setModeKey("key.mouse.middle");
        before = silk();
        context.getInput().pressKey(InputConstants.getKey("key.mouse.middle"));
        context.waitTicks(5);
        check("a mouse button works too", silk() != before && chimes().size() == 1);
        setModeKey("key.keyboard.v");

        // The recipe book: the letter v belongs to the search box while somebody types there.
        before = silk();
        click(slotCorner(false)[0] + 104 + 10, context.computeOnClient(client -> client.getWindow().getGuiScaledHeight() / 2 - 22 + 9));
        click(context.computeOnClient(client -> (client.getWindow().getGuiScaledWidth() - 147) / 2 - 86 + 60), slotCorner(true)[1] + 20);
        check("scene: the search box has the focus", context.computeOnClient(client -> {
            Object book = read(AbstractRecipeBookScreen.class, GameVersion.screen(client), "recipeBookComponent");
            return ((EditBox) read(RecipeBookComponent.class, book, "searchBox")).isFocused();
        }));
        hover(36, true);
        press("key.keyboard.v");
        check("typing in the recipe book does not switch the pickaxe", silk() == before && chimes().isEmpty());
        click(slotCorner(true)[0] + 104 + 10, context.computeOnClient(client -> client.getWindow().getGuiScaledHeight() / 2 - 22 + 9));
        hover(36, false);
        press("key.keyboard.v");
        check("the key works again with the recipe book closed", silk() != before && chimes().size() == 1);
        closeScreen();
        run("clear @p");
    }

    private void checkSwitchSounds() {
        for (String tool : List.of("pickaxe", "shovel")) {
            run("item replace entity @p hotbar.0 with celestium:celestium_" + tool);
            context.waitTicks(5);
            for (boolean on : new boolean[] {true, false}) {
                context.getInput().pressKey(options -> options.keyUse);
                context.waitTicks(10);
                boolean enabled = server.computeOnServer(minecraft -> {
                    ItemStack stack = player(minecraft).getMainHandItem();
                    return tool.equals("pickaxe") ? CelestiumPickaxeHelper.isAreaMiningEnabled(stack) : CelestiumShovelHelper.isAreaMiningEnabled(stack);
                });
                List<Float> heard = chimes();
                check("3x3 mode of the " + tool + (on ? " on, high" : " off, low") + " chime: " + heard, enabled == on && heard.equals(List.of(on ? SwitchSound.ON_PITCH : SwitchSound.OFF_PITCH)));
            }
        }
        run("clear @p");
        context.waitTicks(5);
        press("key.keyboard.x");
        check("no chime when Vision cannot start", chimes().isEmpty());
        run("item replace entity @p armor.head with celestium:celestium_helmet");
        context.waitTicks(5);
        press("key.keyboard.x");
        check("Vision on, high chime", chimes().equals(List.of(SwitchSound.ON_PITCH)));
        press("key.keyboard.x");
        check("Vision off, low chime", chimes().equals(List.of(SwitchSound.OFF_PITCH)));
        run("clear @p");
    }

    /** Minecraft shows 234 x 113 pixels of the page, and an advancement covers 28 x 27 of them. */
    private void checkAdvancementPage() {
        run("advancement grant @p only celestium:celestium/executioner_of_the_deep", "advancement grant @p only celestium:celestium/beyond_netherite");
        openAdvancements("started");
        // The page pauses the game, so it must be closed for the news to arrive.
        closeScreen();
        run("advancement grant @p from celestium:celestium/root");
        openAdvancements("complete");

        Map<String, int[]> places = context.computeOnClient(client -> {
            Object tab = read(AdvancementsScreen.class, GameVersion.screen(client), "selectedTab");
            Map<String, int[]> result = new HashMap<>();
            ((Map<?, ?>) read(AdvancementTab.class, tab, "widgets")).forEach((advancement, widget) -> result.put(
                    ((AdvancementHolder) advancement).id().toString(), new int[] {((AdvancementWidget) widget).getX(), ((AdvancementWidget) widget).getY()}));
            return result;
        });
        check("the page shows all 13 advancements: " + places.keySet(), places.keySet().equals(ADVANCEMENTS.stream().map(name -> "celestium:celestium/" + name).collect(Collectors.toSet())));
        int width = places.values().stream().mapToInt(place -> place[0] + 28).max().orElse(0);
        int height = places.values().stream().mapToInt(place -> place[1] + 27).max().orElse(0);
        check("the page fits without scrolling: " + width + " x " + height, width <= 234 && height <= 113);
        boolean apart = places.values().stream().allMatch(one -> places.values().stream()
                .allMatch(other -> one == other || Math.abs(one[0] - other[0]) >= 36 || Math.abs(one[1] - other[1]) >= 27));
        check("there is space for the lines between the columns", apart);

        int[] middle = context.computeOnClient(client -> new int[] {client.getWindow().getGuiScaledWidth() / 2, client.getWindow().getGuiScaledHeight() / 2});
        for (String name : NEW_ADVANCEMENTS) {
            int[] place = places.get("celestium:celestium/" + name);
            moveTo(middle[0] - width / 2 + place[0] + 14, middle[1] + 4 - height / 2 + place[1] + 13);
            context.waitTicks(10);
            GameVersion.takeScreenshot(context, "controls-advancements-" + name);
        }
        closeScreen();
        for (String name : ADVANCEMENTS) {
            run("advancement revoke @p only celestium:celestium/" + name);
        }
        run("clear @p");
    }

    private void openAdvancements(String state) {
        context.waitTicks(10);
        context.setScreen(() -> new AdvancementsScreen(Minecraft.getInstance().getConnection().getAdvancements()));
        context.getInput().setCursorPos(2, 2);
        context.runOnClient(GameVersion::clearToasts);
        context.waitTicks(5);
        GameVersion.takeScreenshot(context, "controls-advancements-" + state);
    }

    private void checkRage() {
        run("item replace entity @p hotbar.0 with celestium:celestium_sword");
        for (int kill = 1; kill <= 10; kill++) {
            check("no Seeing Red before the 10th kill", !done("seeing_red"));
            run("summon cow 0.5 80 2.5 {NoAI:1b,Health:1f}");
            context.waitTicks(2);
            server.runOnServer(minecraft -> {
                ServerPlayer player = player(minecraft);
                player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4), entity -> entity != player && entity.isAlive()).forEach(player::attack);
            });
            context.waitTicks(2);
        }
        check("10 rage gives Seeing Red", done("seeing_red"));
        run("kill @e[type=!player]", "clear @p");
    }

    private void checkVein() {
        run("item replace entity @p hotbar.0 with celestium:celestium_pickaxe");
        for (int ores : new int[] {19, 20}) {
            run("fill 0 80 4 0 99 4 air", "fill 0 80 4 0 " + (79 + ores) + " 4 coal_ore", "fill 1 80 4 1 99 4 stone");
            context.waitTicks(5);
            server.runOnServer(minecraft -> player(minecraft).gameMode.destroyBlock(new BlockPos(0, 81, 4)));
            context.waitTicks(5);
            int left = server.computeOnServer(minecraft -> {
                int count = 0;
                for (int y = 80; y < 100; y++) {
                    count += minecraft.overworld().getBlockState(new BlockPos(0, y, 4)).is(Blocks.COAL_ORE) ? 1 : 0;
                }
                return count;
            });
            check("scene: the vein of " + ores + " is gone", left == 0);
            check(ores + " ores give " + (ores < 20 ? "nothing" : "Motherlode"), done("motherlode") == (ores >= 20));
        }
        run("fill 1 80 4 1 99 4 air", "kill @e[type=!player]", "clear @p");
    }

    private void checkClimb() {
        run("item replace entity @p armor.feet with celestium:celestium_boots");
        // Two climbs of 24 blocks are not one climb of 30.
        for (int top : new int[] {104, 104, 114}) {
            run("fill -2 80 3 2 " + top + " 3 stone", "tp @p 0.5 80 2.6 0 0");
            context.waitTicks(10);
            context.getInput().holdKey(options -> options.keyShift);
            context.getInput().holdKey(options -> options.keyUp);
            context.waitTicks((top - 80) * 5 + 30);
            double height = server.computeOnServer(minecraft -> player(minecraft).getY()) - 80;
            context.getInput().releaseKey(options -> options.keyUp);
            context.getInput().releaseKey(options -> options.keyShift);
            check("scene: the player climbed " + height + " blocks", height > top - 80 - 1);
            check("a climb of " + (top - 79) + " blocks gives " + (top < 110 ? "nothing" : "Who Needs Ladders?"), done("who_needs_ladders") == (top > 110));
        }
        run("tp @p 0.5 80 0.5 0 60", "fill -2 80 3 2 114 3 air", "clear @p");
        context.waitTicks(10);
    }

    private void slam() {
        run("item replace entity @p hotbar.0 with celestium:celestium_shovel", "execute as @p at @s run tp @s ~ ~ ~ 0 90");
        context.waitTicks(10);
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().holdKeyFor(options -> options.keyAttack, 2);
        context.waitFor(client -> client.player.onGround());
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(10);
        check("scene: the slam happened", server.computeOnServer(minecraft -> net.inklinggamer.celestium.player.CelestiumShovelManager.getSlamCooldown(player(minecraft)) > 0));
    }

    private boolean done(String advancement) {
        return server.computeOnServer(minecraft -> player(minecraft).getAdvancements()
                .getOrStartProgress(minecraft.getAdvancements().get(Identifier.fromNamespaceAndPath("celestium", "celestium/" + advancement))).isDone());
    }

    private boolean silk() {
        return server.computeOnServer(minecraft -> CelestiumPickaxeHelper.isSilkModeEnabled(player(minecraft).getInventory().getItem(0)));
    }

    /** The pitches since the last call. */
    private List<Float> chimes() {
        List<Float> heard = List.copyOf(chimes);
        chimes.clear();
        return heard;
    }

    private void press(String key) {
        context.getInput().pressKey(InputConstants.getKey(key));
        context.waitTicks(10);
    }

    private void setModeKey(String key) {
        context.runOnClient(client -> {
            for (KeyMapping mapping : client.options.keyMappings) {
                if (mapping.getName().equals(MODE_KEY)) {
                    mapping.setKey(InputConstants.getKey(key));
                }
            }
            KeyMapping.resetMapping();
        });
    }

    private void openInventory() {
        context.getInput().pressKey(options -> options.keyInventory);
        context.waitTicks(5);
        check("scene: the inventory is open", context.computeOnClient(client -> GameVersion.screen(client) instanceof InventoryScreen));
    }

    private void closeScreen() {
        context.setScreen(() -> null);
        context.waitTicks(3);
    }

    /** The top left corner of the inventory, which moves to the right for the recipe book. */
    private int[] slotCorner(boolean recipeBook) {
        return context.computeOnClient(client -> {
            int width = client.getWindow().getGuiScaledWidth();
            return new int[] {recipeBook ? 177 + (width - 176 - 200) / 2 : (width - 176) / 2, (client.getWindow().getGuiScaledHeight() - 166) / 2};
        });
    }

    private void hover(int slot, boolean recipeBook) {
        int[] corner = slotCorner(recipeBook);
        int column = slot % 9, row = slot / 9;
        moveTo(corner[0] + 8 + column * 18 + 8, corner[1] + (row == 4 ? 142 : 84 + (row - 1) * 18) + 8);
    }

    private void moveTo(int x, int y) {
        int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
        context.getInput().setCursorPos(x * scale, y * scale);
        context.waitTicks(3);
    }

    private void click(int x, int y) {
        moveTo(x, y);
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(5);
    }

    private void check(String name, boolean passed) {
        System.out.println("CONTROLS " + (passed ? "PASS " : "FAIL ") + name);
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
