package net.inklinggamer.celestium.client.xray;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.inklinggamer.celestium.client.CelestiumSettingsScreen;
import net.inklinggamer.celestium.client.CelestiumTreePreview;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumTreeFellingManager;
import net.inklinggamer.celestium.world.CelestiumPlacedLogState;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Tree felling with the Celestium Axe (phase 9 of 1.3): the preview against the logs the server really fells, drops, fast leaf decay,
 * placed logs, replanting, the player's switch, the server setting, other tree mods, and the gold outline with every shader pack.
 */
public final class TreeFellingClientGameTest implements FabricClientGameTest {
    private static final Path SERVER_FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-server.properties");
    /** The trees grow at 0 100 4 on a grass field; the player stands 7.5 blocks away, so drops cannot reach the player. */
    private static final BlockPos TREE = new BlockPos(0, 100, 4);
    private static final AABB ARENA = new AABB(-12, 99, -4, 13, 141, 21);
    /** Tree mods that -PextraModJars can add. With one of them, only the checks of working together run: the rest expects Celestium alone. */
    private static final List<String> TREE_MODS = List.of("fallingtree", "treeharvester");

    /** A stand-in for another tree mod: it fells the rest of the tree before the clicked log breaks. */
    private static volatile boolean otherModFells;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private TestWorldSave save;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        List<String> treeMods = TREE_MODS.stream().filter(FabricLoader.getInstance()::isModLoaded).toList();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (otherModFells && player.getMainHandItem().is(ModItems.CELESTIUM_AXE) && state.is(Blocks.OAK_LOG)) {
                for (BlockPos other : BlockPos.betweenClosed(pos.offset(-6, -6, -6), pos.offset(6, 30, 6))) {
                    if (!other.equals(pos) && level.getBlockState(other).is(Blocks.OAK_LOG)) {
                        level.destroyBlock(other, true, player);
                    }
                }
            }
            return true;
        });
        context.runOnClient(client -> {
            client.options.renderDistance().set(6);
            client.options.pauseOnLostFocus = false;
        });
        context.getInput().resizeWindow(854, 480);
        if (iris) {
            context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
        }
        context.runOnClient(client -> CelestiumClientOptions.setAutoReplant(true));

        open();
        if (!treeMods.isEmpty()) {
            try (var world = openWorld()) {
                step("real tree mods", () -> checkRealTreeMods(treeMods));
            }
            if (!failures.isEmpty()) {
                throw new AssertionError("Tree felling with " + treeMods + " is wrong:\n - " + String.join("\n - ", failures));
            }
            return;
        }
        try (var world = openWorld()) {
            step("pictures, shaders off", () -> checkPicture("shaders off"));
            if (iris) {
                for (String pack : VisionOutlineClientGameTest.shaderPacks()) {
                    context.runOnClient(client -> VisionClientGameTest.useShaderPack(pack));
                    context.waitTicks(60);
                    step("pictures, " + pack, () -> checkPicture(pack));
                }
                context.runOnClient(client -> VisionClientGameTest.useShaderPack(null));
                context.waitTicks(20);
            }
            if (!iris) {
                step("oak", this::checkOak);
                step("dark oak", this::checkDarkOak);
                step("shared leaves", this::checkSharedLeaves);
                step("placed logs", this::checkPlacedLogs);
                step("sneaking and other axes", this::checkSneakingAndOtherAxes);
                step("cut in the middle", this::checkMiddleCut);
                step("limit", this::checkLimit);
                step("nether and mushroom trees", this::checkNetherAndMushrooms);
                step("saplings", this::checkSaplings);
                step("dormant axe", this::checkDormantAxe);
                step("world border", this::checkWorldBorder);
                step("settings screen", this::checkSettingsScreen);
            }
        }
        if (!iris) {
            // The player's choice reaches the server again after joining.
            try (var world = openWorld()) {
                check("the server knows after joining again that the player turned auto-replant off",
                        !server.computeOnServer(minecraft -> CelestiumTreeFellingManager.isAutoReplant(player(minecraft))));
                context.runOnClient(client -> CelestiumClientOptions.setAutoReplant(true));
                context.waitTicks(5);
                check("turning it on again reaches the server", server.computeOnServer(minecraft -> CelestiumTreeFellingManager.isAutoReplant(player(minecraft))));
                step("other tree mod", this::checkOtherTreeMod);
            }
            step("server setting off", this::checkServerSettingOff);
        }

        if (!failures.isEmpty()) {
            throw new AssertionError("Tree felling is wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private void open() {
        try {
            Files.deleteIfExists(SERVER_FILE);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext openWorld() {
        var world = save == null ? context.worldBuilder().create() : save.open();
        server = world.getServer();
        save = world.getWorldSave();
        run("gamerule spawn_mobs false", "gamerule random_tick_speed 0", "gamerule advance_time false", "time set 6000", "weather clear",
                "gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 4 true",
                "attribute @p minecraft:block_interaction_range base set 10", "forceload add -16 -8 16 24");
        context.waitTicks(40);
        return world;
    }

    // ---------- scenes ----------

    private void checkOak() {
        scene("place feature minecraft:oak 0 100 4");
        give("oak_sapling 3");
        Set<BlockPos> logs = blocks(Blocks.OAK_LOG);
        int leaves = blocks(Blocks.OAK_LEAVES).size();
        check("scene: an oak with logs and leaves (" + logs.size() + ", " + leaves + ")", logs.size() >= 4 && leaves > 20);
        Set<BlockPos> shown = aimAndPreview(TREE.above());
        check("the preview shows all " + logs.size() + " logs: " + shown.size(), shown.equals(logs));
        check("the log count below the crosshair is the preview", context.computeOnClient(client -> CelestiumTreePreview.blocks().size()) == logs.size());
        fell(TREE.above());
        Set<BlockPos> left = blocks(Blocks.OAK_LOG);
        check("one click felled every log of the oak: " + left.size() + " left (" + left + ")", left.isEmpty());
        int dropped = items(Items.OAK_LOG);
        check("each log dropped once or twice: " + dropped + " for " + logs.size(), dropped >= logs.size() && dropped <= 2 * logs.size());
        int ticks = waitUntil(() -> blocks(Blocks.OAK_LEAVES).isEmpty(), 100);
        check("the leaves decayed fast: all " + leaves + " gone after " + ticks + " ticks (random ticks are off)", ticks <= 100);
        check("an oak sapling was planted where the trunk stood", block(TREE).is(Blocks.OAK_SAPLING));
        check("one sapling was taken from the inventory", count(Items.OAK_SAPLING) == 2);
    }

    private void checkDarkOak() {
        scene("place feature minecraft:dark_oak 0 100 4");
        give("dark_oak_sapling 5");
        Set<BlockPos> logs = blocks(Blocks.DARK_OAK_LOG);
        int lowest = logs.stream().mapToInt(BlockPos::getY).min().orElse(0);
        Set<BlockPos> base = logs.stream().filter(pos -> pos.getY() == lowest).collect(Collectors.toSet());
        check("scene: a dark oak with a 2x2 trunk (" + logs.size() + " logs, base " + base.size() + ")", logs.size() >= 20 && base.size() == 4);
        Set<BlockPos> shown = aimAndPreview(TREE.above());
        check("the preview of the dark oak shows all " + logs.size() + " logs: " + shown.size(), shown.equals(logs));
        fell(TREE.above());
        check("the dark oak is felled", blocks(Blocks.DARK_OAK_LOG).isEmpty());
        // About half of the natural logs drop twice: 4.5 standard deviations around the middle.
        int n = logs.size();
        int dropped = items(Items.DARK_OAK_LOG);
        double spread = 4.5 * 0.5 * Math.sqrt(n);
        check("about half of the " + n + " logs dropped double: " + dropped, dropped >= n + n / 2.0 - spread && dropped <= n + n / 2.0 + spread);
        check("four saplings in the 2x2 base", base.stream().allMatch(pos -> block(pos).is(Blocks.DARK_OAK_SAPLING)));
        check("four saplings were taken", count(Items.DARK_OAK_SAPLING) == 1);
        waitUntil(() -> blocks(Blocks.DARK_OAK_LEAVES).isEmpty(), 100);
        context.waitTicks(5);
        check("the leaves are gone and dropped their normal loot (saplings, sticks or apples)",
                blocks(Blocks.DARK_OAK_LEAVES).isEmpty() && items(Items.DARK_OAK_SAPLING) + items(Items.STICK) + items(Items.APPLE) > 0);
    }

    private void checkSharedLeaves() {
        // Two trunks 4 apart under one roof of leaves: the leaves near the other trunk must stay.
        scene("fill 0 100 4 0 103 4 oak_log", "fill 4 100 4 4 103 4 oak_log", "fill -2 102 2 6 105 6 oak_leaves[persistent=false] keep");
        context.waitTicks(30);
        check("scene: the leaves know how far the logs are", block(new BlockPos(3, 103, 4)).getValue(LeavesBlock.DISTANCE) == 1
                && block(new BlockPos(-2, 105, 2)).getValue(LeavesBlock.DISTANCE) == 6);
        Set<BlockPos> leaves = blocks(Blocks.OAK_LEAVES);
        Set<BlockPos> other = Set.of(new BlockPos(4, 100, 4), new BlockPos(4, 101, 4), new BlockPos(4, 102, 4), new BlockPos(4, 103, 4));
        Set<BlockPos> shown = aimAndPreview(TREE.above());
        check("the preview shows only the clicked tree: " + shown.size(), shown.size() == 4 && shown.stream().allMatch(pos -> pos.getX() == 0));
        fell(TREE.above());
        context.waitTicks(80);
        // Like the game: leaves stay when a path of at most 6 steps through leaves leads to a log of the other tree.
        Set<BlockPos> expected = new HashSet<>();
        Set<BlockPos> layer = new HashSet<>(other);
        for (int step = 1; step <= 6; step++) {
            Set<BlockPos> next = new HashSet<>();
            for (BlockPos pos : layer) {
                for (Direction direction : Direction.values()) {
                    BlockPos near = pos.relative(direction);
                    if (leaves.contains(near) && expected.add(near)) {
                        next.add(near);
                    }
                }
            }
            layer = next;
        }
        Set<BlockPos> left = blocks(Blocks.OAK_LEAVES);
        check("the other tree keeps its logs", other.stream().allMatch(pos -> block(pos).is(Blocks.OAK_LOG)));
        check("exactly the leaves held by the other tree stay: " + left.size() + " of " + expected.size(), left.equals(expected));
    }

    private void checkPlacedLogs() {
        scene("place feature minecraft:oak 0 100 4");
        Set<BlockPos> natural = blocks(Blocks.OAK_LOG);
        // The player puts two logs on the ground on both sides of the trunk, really placing them. Higher up they could hit leaves.
        give("oak_log 2");
        BlockPos first = new BlockPos(1, 100, 4);
        BlockPos second = new BlockPos(-1, 100, 4);
        place(first, Direction.UP, first.below());
        place(second, Direction.UP, second.below());
        check("scene: the player placed two logs", block(first).is(Blocks.OAK_LOG) && block(second).is(Blocks.OAK_LOG));
        check("placed logs are remembered", placed(first) && placed(second));
        Set<BlockPos> shown = aimAndPreview(TREE.above());
        check("the preview leaves out the placed logs: " + shown.size() + " of " + natural.size(), shown.equals(natural));
        fell(TREE.above());
        check("the placed logs stay", block(first).is(Blocks.OAK_LOG) && block(second).is(Blocks.OAK_LOG));
        check("the natural logs are felled", natural.stream().noneMatch(pos -> block(pos).is(Blocks.OAK_LOG)));
        check("placed logs drop once: none of them was broken", items(Items.OAK_LOG) <= 2 * natural.size());

        // Crimson stems, mushroom blocks and wart blocks that players place are remembered too.
        give("crimson_stem 1");
        BlockPos stem = new BlockPos(-3, 100, 4);
        place(stem, Direction.UP, stem.below());
        check("a placed crimson stem is remembered", block(stem).is(Blocks.CRIMSON_STEM) && placed(stem));
        give("nether_wart_block 1");
        place(stem.above(), Direction.UP, stem);
        check("a placed wart block is remembered", block(stem.above()).is(Blocks.NETHER_WART_BLOCK) && placed(stem.above()));
        aim(stem);
        check("a placed stem under a placed wart block is no tree", preview().isEmpty());
        breakBlock(stem);
        context.waitTicks(30);
        check("breaking a placed block forgets it", !placed(stem));
        check("the placed wart block does not decay", block(stem.above()).is(Blocks.NETHER_WART_BLOCK));

        // A frame of logs without natural leaves, like a house: one log at a time.
        scene("fill -2 100 4 2 103 4 oak_log", "fill -1 101 4 1 102 4 air", "fill -2 104 3 2 104 5 oak_leaves[persistent=true]");
        aim(TREE.above());
        check("logs without natural leaves have no preview (a house)", preview().isEmpty());
        int before = blocks(Blocks.OAK_LOG).size();
        breakBlock(TREE);
        check("a house loses one log, not all", blocks(Blocks.OAK_LOG).size() == before - 1);
    }

    private void checkSneakingAndOtherAxes() {
        scene("place feature minecraft:birch 0 100 4");
        int logs = blocks(Blocks.BIRCH_LOG).size();
        aimAndPreview(TREE.above());
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(8);
        check("sneaking hides the preview", preview().isEmpty());
        fell(TREE.above());
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(5);
        check("sneaking chops one log", blocks(Blocks.BIRCH_LOG).size() == logs - 1);
        equip("minecraft:netherite_axe");
        aim(TREE.above().above());
        check("other axes have no preview", preview().isEmpty());
        fell(TREE.above().above());
        check("other axes chop one log", blocks(Blocks.BIRCH_LOG).size() == logs - 2);
        equip("celestium:celestium_axe");
    }

    private void checkMiddleCut() {
        scene("place feature minecraft:cherry 0 100 4");
        Set<BlockPos> logs = blocks(Blocks.CHERRY_LOG);
        BlockPos high = TREE.above(2);
        check("scene: the cherry trunk goes up at least 3 logs", block(high).is(Blocks.CHERRY_LOG));
        Set<BlockPos> shown = aimAndPreview(high);
        check("a cut in the middle also shows the stump below: " + shown.size() + " of " + logs.size(), shown.equals(logs));
        if (!shown.equals(logs)) {
            log("cherry logs not shown: " + logs.stream().filter(pos -> !shown.contains(pos)).toList() + ", shown but no log: " + shown.stream().filter(pos -> !logs.contains(pos)).toList());
        }
        fell(high);
        check("the whole cherry is felled, also the bent trunk and the stump", blocks(Blocks.CHERRY_LOG).isEmpty());
    }

    private void checkLimit() {
        scene("fill -1 100 3 1 119 5 oak_log", "fill -3 120 1 3 121 7 oak_leaves[persistent=false]");
        context.waitTicks(10);
        // The front of the 3x3 trunk.
        BlockPos front = new BlockPos(0, 101, 3);
        Set<BlockPos> shown = aimAndPreview(front);
        check("a tree of 180 logs shows 128: " + shown.size(), shown.size() == 128);
        fell(front);
        int left = blocks(Blocks.OAK_LOG).size();
        check("128 logs are felled, 52 stay: " + left, left == 52);
        check("the 52 that stay are the ones the preview did not show", blocks(Blocks.OAK_LOG).stream().noneMatch(shown::contains));
    }

    private void checkNetherAndMushrooms() {
        // Huge fungi differ a lot in shape: three of them.
        for (String kind : List.of("crimson", "crimson", "warped")) {
            Block stemBlock = kind.equals("crimson") ? Blocks.CRIMSON_STEM : Blocks.WARPED_STEM;
            Block wartBlock = kind.equals("crimson") ? Blocks.NETHER_WART_BLOCK : Blocks.WARPED_WART_BLOCK;
            scene("fill -3 99 1 3 99 7 " + kind + "_nylium", "place feature minecraft:" + kind + "_fungus_planted 0 100 4");
            give(kind + "_fungus 2");
            Set<BlockPos> stems = blocks(stemBlock);
            int warts = blocks(wartBlock).size();
            check("scene: a " + kind + " fungus (" + stems.size() + " stems, " + warts + " wart blocks)", stems.size() >= 4 && warts > 5);
            // Wart blocks that touch nothing of the fungus (loose pieces, or cut off by the window) are not part of the tree.
            Set<BlockPos> hat = attached(stems, blocks(state -> state.is(wartBlock) || state.is(Blocks.SHROOMLIGHT)));
            Set<BlockPos> shown = aimAndPreview(TREE.above());
            check(kind + ": the preview shows every stem", shown.equals(stems));
            fell(TREE.above());
            check(kind + ": every stem is felled", blocks(stemBlock).isEmpty());
            Item stemItem = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(kind + "_stem"));
            check(kind + ": stems never drop double: " + items(stemItem) + " for " + stems.size(), items(stemItem) == stems.size());
            Predicate<BlockState> hatBlock = state -> state.is(wartBlock) || state.is(Blocks.SHROOMLIGHT);
            int ticks = waitUntil(() -> blocks(hatBlock).stream().noneMatch(hat::contains), 100);
            Set<BlockPos> left = blocks(hatBlock);
            left.retainAll(hat);
            check(kind + ": the " + hat.size() + " wart blocks and shroomlights of the hat fall fast: " + ticks + " ticks, left " + left, ticks <= 100);
            check(kind + ": the wart blocks drop themselves", items(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(kind.equals("crimson") ? "nether_wart_block" : "warped_wart_block"))) > 0);
            Block fungus = kind.equals("crimson") ? Blocks.CRIMSON_FUNGUS : Blocks.WARPED_FUNGUS;
            check(kind + ": a fungus was planted on the nylium", block(TREE).is(fungus)
                    && count(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(kind + "_fungus"))) == 1);
        }

        scene("fill -3 99 1 3 99 7 mycelium", "place feature minecraft:huge_red_mushroom 0 100 4");
        give("red_mushroom 1");
        Set<BlockPos> stem = blocks(Blocks.MUSHROOM_STEM);
        int caps = blocks(Blocks.RED_MUSHROOM_BLOCK).size();
        check("scene: a huge red mushroom (" + stem.size() + " stem, " + caps + " cap)", stem.size() >= 4 && caps > 10);
        check("the preview shows the stem", aimAndPreview(TREE.above()).equals(stem));
        fell(TREE.above());
        check("the stem is felled", blocks(Blocks.MUSHROOM_STEM).isEmpty());
        int ticks = waitUntil(() -> blocks(Blocks.RED_MUSHROOM_BLOCK).isEmpty(), 100);
        check("the cap falls fast: " + ticks + " ticks, left " + blocks(Blocks.RED_MUSHROOM_BLOCK), ticks <= 100);
        check("a red mushroom was planted on the mycelium", block(TREE).is(Blocks.RED_MUSHROOM) && count(Items.RED_MUSHROOM) == 0);
    }

    private void checkSaplings() {
        // Azalea trees have oak logs: the sapling comes from the leaves.
        scene("place feature minecraft:azalea_tree 0 100 4");
        give("azalea 1");
        give("oak_sapling 1");
        Set<BlockPos> logs = blocks(Blocks.OAK_LOG);
        check("scene: an azalea tree", !logs.isEmpty() && !blocks(Blocks.AZALEA_LEAVES).isEmpty() || !blocks(Blocks.FLOWERING_AZALEA_LEAVES).isEmpty());
        BlockPos bottom = logs.stream().min((a, b) -> a.getY() - b.getY()).orElse(TREE);
        aimAndPreview(TREE.above());
        fell(TREE.above());
        check("an azalea tree gets an azalea, not an oak sapling: " + block(bottom), block(bottom).is(Blocks.AZALEA) || block(bottom).is(Blocks.FLOWERING_AZALEA));
        check("the oak sapling stays in the inventory", count(Items.OAK_SAPLING) == 1);

        scene("place feature minecraft:oak 0 100 4");
        clearInventory();
        fell(TREE.above());
        check("without a sapling nothing is planted", block(TREE).isAir());

        scene("place feature minecraft:oak 0 100 4");
        give("oak_sapling 4");
        context.runOnClient(client -> CelestiumClientOptions.setAutoReplant(false));
        context.waitTicks(5);
        check("the player's choice reaches the server", !server.computeOnServer(minecraft -> CelestiumTreeFellingManager.isAutoReplant(player(minecraft))));
        fell(TREE.above());
        check("with auto-replant off nothing is planted", block(TREE).isAir() && count(Items.OAK_SAPLING) == 4);
        context.runOnClient(client -> CelestiumClientOptions.setAutoReplant(true));
        context.waitTicks(5);

        scene("place feature minecraft:dark_oak 0 100 4");
        clearInventory();
        give("dark_oak_sapling 2");
        Set<BlockPos> base = lowest(blocks(Blocks.DARK_OAK_LOG));
        fell(TREE.above());
        long planted = base.stream().filter(pos -> block(pos).is(Blocks.DARK_OAK_SAPLING)).count();
        check("with fewer than 4 saplings a 2x2 tree gets one: " + planted, planted == 1 && count(Items.DARK_OAK_SAPLING) == 1);

        scene("place feature minecraft:oak 0 100 4");
        run("gamemode creative @a");
        give("oak_sapling 1");
        fell(TREE.above());
        check("in Creative the tree is felled and the sapling planted, but not taken", blocks(Blocks.OAK_LOG).isEmpty()
                && block(TREE).is(Blocks.OAK_SAPLING) && count(Items.OAK_SAPLING) == 1);
        run("gamemode survival @a");
        // Back to the setting that the world after this one expects.
        context.runOnClient(client -> CelestiumClientOptions.setAutoReplant(false));
        context.waitTicks(5);
    }

    private void checkDormantAxe() {
        scene("place feature minecraft:birch 0 100 4");
        int logs = blocks(Blocks.BIRCH_LOG).size();
        // 3 uses left: the click and one more log; then the axe is dormant and stops.
        equip("celestium:celestium_axe[damage=" + (ModItems.CELESTIUM_AXE.getDefaultInstance().getMaxDamage() - 3) + "]");
        fell(TREE.above());
        check("an axe that goes dormant stops: " + (logs - blocks(Blocks.BIRCH_LOG).size()) + " logs felled", logs - blocks(Blocks.BIRCH_LOG).size() == 2);
        aim(TREE.above(3));
        check("a dormant axe has no preview", preview().isEmpty());
        equip("celestium:celestium_axe");
    }

    private void checkWorldBorder() {
        scene("fill 0 100 4 0 105 4 oak_log", "fill 1 105 4 6 105 4 oak_log", "fill -2 106 2 6 107 6 oak_leaves[persistent=false]",
                "worldborder center 0 4", "worldborder set 9");
        context.waitTicks(10);
        Set<BlockPos> shown = aimAndPreview(TREE.above());
        check("the preview stops at the world border: " + shown.size(), shown.stream().allMatch(pos -> pos.getX() <= 4) && shown.size() >= 6);
        fell(TREE.above());
        check("logs beyond the world border stay", block(new BlockPos(5, 105, 4)).is(Blocks.OAK_LOG) && block(new BlockPos(6, 105, 4)).is(Blocks.OAK_LOG));
        check("logs inside are felled", !block(new BlockPos(0, 105, 4)).is(Blocks.OAK_LOG) && !block(new BlockPos(3, 105, 4)).is(Blocks.OAK_LOG));
        run("worldborder center 0 0", "worldborder set 59999968");
    }

    private void checkSettingsScreen() {
        context.runOnClient(client -> GameVersion.setScreen(client, new CelestiumSettingsScreen(null)));
        context.waitTicks(5);
        GameVersion.takeScreenshot(context, "tree-settings-screen");
        double[] middle = context.computeOnClient(client -> {
            AbstractWidget button = widget(GameVersion.screen(client), "Auto-Replant");
            int scale = client.getWindow().getGuiScale();
            return button == null ? null : new double[] {(button.getX() + button.getWidth() / 2.0D) * scale, (button.getY() + button.getHeight() / 2.0D) * scale};
        });
        check("the settings screen has the Auto-Replant switch", middle != null);
        if (middle != null) {
            boolean before = context.computeOnClient(client -> CelestiumClientOptions.isAutoReplantEnabled());
            context.getInput().setCursorPos(middle[0], middle[1]);
            context.waitTicks(2);
            context.getInput().pressKey(options -> options.keyAttack);
            context.waitTicks(5);
            boolean after = context.computeOnClient(client -> CelestiumClientOptions.isAutoReplantEnabled());
            check("clicking it switches the option", after != before);
            check("the server hears the new choice", server.computeOnServer(minecraft -> CelestiumTreeFellingManager.isAutoReplant(player(minecraft))) == after);
            check("the choice is saved", text(FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties")).contains("autoReplant=" + after));
            context.getInput().pressKey(options -> options.keyAttack);
            context.waitTicks(5);
        }
        context.runOnClient(client -> GameVersion.setScreen(client, null));
        context.waitTicks(5);
    }

    /**
     * Real tree mods (-PextraModJars): every tree falls once with one click and no log drops more often than it should, whichever
     * of the two mods fells it. Celestium steps aside for the kinds the other mod fells and keeps felling the others. Clicks on the
     * second log, on the bottom log and while sneaking, because mods differ in what starts them.
     */
    private void checkRealTreeMods(List<String> mods) {
        log("tree mods in this run: " + mods);
        String[][] clicks = {{"second log", "1", "no"}, {"second log", "1", "no"}, {"bottom log", "0", "no"}, {"second log, sneaking", "1", "yes"}};
        for (String[] click : clicks) {
            scene("place feature minecraft:oak 0 100 4");
            give("oak_sapling 2");
            Set<BlockPos> logs = blocks(Blocks.OAK_LOG);
            boolean leftBefore = CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.OAK_LOG);
            boolean sneaking = click[2].equals("yes");
            if (sneaking) {
                context.getInput().holdKey(options -> options.keyShift);
            }
            fell(TREE.above(Integer.parseInt(click[1])));
            if (sneaking) {
                context.getInput().releaseKey(options -> options.keyShift);
            }
            context.waitTicks(40);
            int left = blocks(Blocks.OAK_LOG).size();
            int dropped = items(Items.OAK_LOG);
            boolean otherMod = CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.OAK_LOG);
            String who = sneaking ? (left == 0 ? "the other mod" : "nobody (one log)") : otherMod ? "the other mod" : "Celestium";
            log(mods + ", " + click[0] + ": " + logs.size() + " logs, " + left + " left, " + dropped + " dropped, felled by " + who);
            if (sneaking) {
                check(mods + ", " + click[0] + ": Celestium chops one log, the other mod may fell the rest: " + left + " left", left == 0 || left == logs.size() - 1);
                check(mods + ", " + click[0] + ": no log dropped twice: " + dropped, dropped <= logs.size() + 1);
            } else {
                check(mods + ", " + click[0] + ": the tree falls with one click: " + left + " logs left", left == 0);
                // Celestium's double drop counts only for logs it breaks; the other mod's logs drop once, the clicked one can get the bonus.
                int most = otherMod && !leftBefore || leftBefore ? logs.size() + 1 : 2 * logs.size();
                check(mods + ", " + click[0] + ": no log dropped more often than it may: " + dropped + " for " + logs.size() + ", at most " + most,
                        dropped >= logs.size() && dropped <= most);
            }
        }
        if (CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.OAK_LOG)) {
            scene("place feature minecraft:oak 0 100 4");
            aim(TREE.above());
            check(mods + ": no Celestium preview on trees the other mod fells", preview().isEmpty());
        } else {
            log(mods + " did not fell oaks on a normal click, so Celestium fells them");
        }

        // Kinds the other mod leaves alone are still felled, by one of the two, once.
        for (String[] kind : new String[][] {{"crimson_nylium", "crimson_fungus_planted", "crimson_stem"}, {"mycelium", "huge_red_mushroom", "mushroom_stem"}}) {
            scene("fill -3 99 1 3 99 7 " + kind[0], "place feature minecraft:" + kind[1] + " 0 100 4");
            Block stem = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(kind[2]));
            int stems = blocks(stem).size();
            fell(TREE.above());
            context.waitTicks(40);
            int dropped = items(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(kind[2])));
            boolean left = CelestiumTreeFellingManager.isLeftToOtherMod(stem);
            log(mods + ", " + kind[1] + ": " + stems + " stems, " + blocks(stem).size() + " left, " + dropped + " dropped, " + (left ? "felled by the other mod" : "felled by Celestium"));
            check(mods + ", " + kind[1] + ": felled with one click", blocks(stem).isEmpty());
            check(mods + ", " + kind[1] + ": every stem dropped at most once: " + dropped + " for " + stems, dropped <= stems);
        }
    }

    /** A stand-in mod fells the tree in its own break event: Celestium must not fell a second time and must step aside. */
    private void checkOtherTreeMod() {
        check("scene: Celestium fells oak trees", !CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.OAK_LOG));
        scene("place feature minecraft:oak 0 100 4");
        Set<BlockPos> logs = blocks(Blocks.OAK_LOG);
        otherModFells = true;
        fell(TREE.above());
        otherModFells = false;
        context.waitTicks(10);
        check("the other mod felled the tree", blocks(Blocks.OAK_LOG).isEmpty());
        check("Celestium leaves oak trees to the other mod", CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.OAK_LOG));
        check("nothing dropped twice except the clicked log: " + items(Items.OAK_LOG) + " for " + logs.size(), items(Items.OAK_LOG) <= logs.size() + 1);
        scene("place feature minecraft:oak 0 100 4");
        int before = blocks(Blocks.OAK_LOG).size();
        aim(TREE.above());
        check("no preview after stepping aside", preview().isEmpty());
        fell(TREE.above());
        check("Celestium fells no oak itself after stepping aside", blocks(Blocks.OAK_LOG).size() == before - 1);
        // The stand-in fells only oaks: Celestium still fells a birch.
        scene("place feature minecraft:birch 0 100 4");
        check("other kinds still have the preview", !aimAndPreview(TREE.above()).isEmpty());
        fell(TREE.above());
        check("other kinds are still felled by Celestium", blocks(Blocks.BIRCH_LOG).isEmpty() && !CelestiumTreeFellingManager.isLeftToOtherMod(Blocks.BIRCH_LOG));
    }

    private void checkServerSettingOff() {
        try {
            Files.writeString(SERVER_FILE, "treeFelling=false\n");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        try (var world = openWorld()) {
            check("the setting arrived: " + CelestiumSettings.client().treeFelling(), !CelestiumSettings.server().treeFelling() && !CelestiumSettings.client().treeFelling());
            scene("place feature minecraft:oak 0 100 4");
            int logs = blocks(Blocks.OAK_LOG).size();
            aim(TREE.above());
            check("no preview with treeFelling=false", preview().isEmpty());
            fell(TREE.above());
            check("one log at a time with treeFelling=false", blocks(Blocks.OAK_LOG).size() == logs - 1);
            List<String> tooltip = tooltip();
            check("the tooltip leaves out felling: " + tooltip, tooltip.stream().noneMatch(line -> line.contains("Fells") || line.contains("chopping")));
        }
        open();
        try (var world = openWorld()) {
            List<String> tooltip = tooltip();
            check("the tooltip names felling and the key: " + tooltip, tooltip.stream().anyMatch(line -> line.contains("Fells a whole tree"))
                    && tooltip.stream().anyMatch(line -> line.startsWith("Hold ") && line.endsWith("while chopping: one log only")));
        }
    }

    // ---------- pictures ----------

    private void checkPicture(String shaders) {
        scene("place feature minecraft:dark_oak 0 100 4");
        context.waitTicks(20);
        check("scene, " + shaders + ": the preview shows the dark oak", !aimAndPreview(TREE.above()).isEmpty());
        BufferedImage with = picture("tree", shaders);
        // The same view with another axe, which has no preview. Sneaking would move the camera.
        equip("minecraft:netherite_axe");
        BufferedImage without = picture("tree-other-axe", shaders);
        equip("celestium:celestium_axe");
        int gold = gold(without, with);
        check("gold outline, " + shaders + ": " + gold + " pixels, at least 800 needed", gold >= 800);
    }

    private BufferedImage picture(String name, String shaders) {
        Path file = GameVersion.takeScreenshot(context, name + "-" + shaders.replaceAll("[^A-Za-z0-9]+", "-"));
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Pixels that became more yellow than before: red and green up, compared with blue. Shader packs tint and darken the lines differently. */
    private static int gold(BufferedImage before, BufferedImage after) {
        int count = 0;
        for (int y = 0; y < after.getHeight() * 0.8D; y++) {
            for (int x = 0; x < after.getWidth() * 0.75D; x++) {
                count += yellowness(after.getRGB(x, y)) - yellowness(before.getRGB(x, y)) > 40 ? 1 : 0;
            }
        }
        return count;
    }

    private static int yellowness(int color) {
        return ((color >> 16 & 255) + (color >> 8 & 255)) / 2 - (color & 255);
    }

    // ---------- helpers ----------

    private void scene(String... commands) {
        run("fill -12 100 -4 12 140 20 air", "fill -12 95 -4 12 98 20 dirt", "fill -12 99 -4 12 99 20 grass_block", "kill @e[type=item]",
                "attribute @p minecraft:block_interaction_range base set 10");
        run(commands);
        // Low leaves, hanging wart blocks, vines and mushroom caps between the player and the trunk would catch the click: a window
        // without them (trunks stay).
        for (String crown : List.of("#minecraft:leaves", "#minecraft:wart_blocks", "shroomlight", "weeping_vines", "weeping_vines_plant",
                "twisting_vines", "twisting_vines_plant", "red_mushroom_block", "brown_mushroom_block")) {
            run("fill -2 100 -4 2 103 3 air replace " + crown);
        }
        run("kill @e[type=item]");
        clearInventory();
        context.waitTicks(10);
    }

    private void clearInventory() {
        run("clear @a", "item replace entity @a weapon.mainhand with celestium:celestium_axe");
        context.waitTicks(2);
    }

    private void give(String item) {
        run("give @a " + item);
        context.waitTicks(2);
    }

    private void equip(String item) {
        run("item replace entity @a weapon.mainhand with " + item);
        context.waitTicks(10);
    }

    /** Looks straight at the north face of a log from 7.5 blocks away. */
    private void aim(BlockPos log) {
        double eyeY = 1.62D;
        double dz = log.getZ() - (TREE.getZ() - 7.5D);
        double pitch = -Math.toDegrees(Math.atan2(log.getY() + 0.5D - (100 + eyeY), dz));
        run(String.format(java.util.Locale.ROOT, "tp @a %.2f 100 %.2f 0 %.3f", log.getX() + 0.5D, TREE.getZ() - 7.5D, pitch));
        context.waitTicks(15);
    }

    private Set<BlockPos> aimAndPreview(BlockPos log) {
        aim(log);
        return preview();
    }

    private Set<BlockPos> preview() {
        context.waitTicks(8);
        return context.computeOnClient(client -> new HashSet<>(CelestiumTreePreview.blocks()));
    }

    private void fell(BlockPos log) {
        aim(log);
        Block kind = block(log).getBlock();
        context.getInput().holdKey(options -> options.keyAttack);
        for (int waited = 0; waited < 100 && block(log).is(kind); waited++) {
            context.waitTick();
        }
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(5);
    }

    private void breakBlock(BlockPos pos) {
        context.getInput().holdKey(options -> options.keyShift);
        fell(pos);
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(3);
    }

    /** Places the first block of the inventory other than the axe, like a real right-click on a face. */
    private void place(BlockPos target, Direction face, BlockPos against) {
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            ServerLevel level = minecraft.overworld();
            ItemStack stack = player.getInventory().getNonEquipmentItems().stream().filter(item -> !item.isEmpty() && !item.is(ModItems.CELESTIUM_AXE))
                    .findFirst().orElse(ItemStack.EMPTY);
            ItemStack held = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(against).relative(face, 0.5D), face, against, false));
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
        });
        context.waitTicks(3);
    }

    private boolean placed(BlockPos pos) {
        return server.computeOnServer(minecraft -> CelestiumPlacedLogState.get(minecraft.overworld()).isPlayerPlaced(pos));
    }

    private BlockState block(BlockPos pos) {
        return server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(pos));
    }

    private Set<BlockPos> blocks(Block kind) {
        return blocks(state -> state.is(kind));
    }

    private Set<BlockPos> blocks(Predicate<BlockState> test) {
        return server.computeOnServer(minecraft -> {
            Set<BlockPos> found = new HashSet<>();
            for (BlockPos pos : BlockPos.betweenClosed((int) ARENA.minX, (int) ARENA.minY, (int) ARENA.minZ, (int) ARENA.maxX - 1, (int) ARENA.maxY - 1, (int) ARENA.maxZ - 1)) {
                if (test.test(minecraft.overworld().getBlockState(pos))) {
                    found.add(pos.immutable());
                }
            }
            return found;
        });
    }

    /** The blocks of {@code candidates} connected to {@code start}, also diagonally. */
    private static Set<BlockPos> attached(Set<BlockPos> start, Set<BlockPos> candidates) {
        Set<BlockPos> found = new HashSet<>();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(start);
        while (!frontier.isEmpty()) {
            BlockPos pos = frontier.removeFirst();
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (candidates.contains(next) && found.add(next.immutable())) {
                    frontier.addLast(next.immutable());
                }
            }
        }
        return found;
    }

    private static Set<BlockPos> lowest(Set<BlockPos> blocks) {
        int y = blocks.stream().mapToInt(BlockPos::getY).min().orElse(0);
        return blocks.stream().filter(pos -> pos.getY() == y).collect(Collectors.toSet());
    }

    private int items(Item item) {
        return server.computeOnServer(minecraft -> minecraft.overworld().getEntitiesOfClass(ItemEntity.class, ARENA.inflate(4)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum());
    }

    private int count(Item item) {
        return server.computeOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            int found = player.getOffhandItem().is(item) ? player.getOffhandItem().getCount() : 0;
            for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
                found += stack.is(item) ? stack.getCount() : 0;
            }
            return found;
        });
    }

    private List<String> tooltip() {
        context.getInput().holdShift();
        context.waitTick();
        List<String> lines = context.computeOnClient(client -> Screen.getTooltipFromItem(client, new ItemStack(ModItems.CELESTIUM_AXE)).stream()
                .map(Component::getString).collect(Collectors.toList()));
        context.getInput().releaseShift();
        context.waitTick();
        return lines;
    }

    private static AbstractWidget widget(net.minecraft.client.gui.components.events.ContainerEventHandler parent, String text) {
        if (parent == null) {
            return null;
        }
        for (var child : parent.children()) {
            if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(text)) {
                return widget;
            }
            AbstractWidget found = child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler container ? widget(container, text) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String text(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException error) {
            return "";
        }
    }

    private int waitUntil(java.util.function.BooleanSupplier done, int maxTicks) {
        for (int ticks = 0; ticks <= maxTicks; ticks += 5) {
            if (done.getAsBoolean()) {
                return ticks;
            }
            context.waitTicks(5);
        }
        return maxTicks + 1;
    }

    private static int manhattan(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }

    private static ServerPlayer player(MinecraftServer minecraft) {
        return minecraft.getPlayerList().getPlayers().getFirst();
    }

    private void step(String name, Runnable step) {
        try {
            step.run();
        } catch (Throwable error) {
            error.printStackTrace(System.out);
            check(name + " crashed: " + error, false);
            context.getInput().releaseKey(options -> options.keyAttack);
            context.getInput().releaseKey(options -> options.keyShift);
        }
    }

    private void log(String text) {
        System.out.println("TREES " + text);
    }

    private void check(String name, boolean passed) {
        System.out.println("TREES " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) {
            failures.add(name);
        }
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }

    /** Short names for the items the checks count. */
    private static final class Items {
        static final Item OAK_LOG = item("oak_log");
        static final Item DARK_OAK_LOG = item("dark_oak_log");
        static final Item CRIMSON_STEM = item("crimson_stem");
        static final Item NETHER_WART_BLOCK = item("nether_wart_block");
        static final Item OAK_SAPLING = item("oak_sapling");
        static final Item DARK_OAK_SAPLING = item("dark_oak_sapling");
        static final Item CRIMSON_FUNGUS = item("crimson_fungus");
        static final Item RED_MUSHROOM = item("red_mushroom");
        static final Item STICK = item("stick");
        static final Item APPLE = item("apple");

        private static Item item(String name) {
            return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name));
        }
    }
}
