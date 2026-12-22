package net.inklinggamer.celestium.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.world.CelestiumPlacedEarthState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/**
 * Shovel bonus drops (phase 9b of 1.3): the halved rates for normal and 3x3 digging, no bonus from blocks a player placed, and how
 * placed blocks are followed when they turn into grass or a path, fall, or are pushed by a piston.
 */
public final class ShovelDropsClientGameTest implements FabricClientGameTest {
    /** The dig layer: 11 by 11 blocks at y 99 on a stone floor; the player stands to the east on a barrier, out of reach of drops. */
    private static final int LAYER_Y = 99;
    private static final int HALF = 5;
    private static final AABB DROPS = new AABB(-9, 95, -9, 10, 112, 10);
    /** Blocks dug per rate check: gold 2.5% gives about 150 (old rate 300), iron 1.5% about 90 (old 180), diamond 0.3% about 18. */
    private static final int RATE_BLOCKS = 6000;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private TestWorldSave save;
    private int checks;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(6);
        });
        log("other mods: " + FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId())
                .filter(id -> !id.startsWith("fabric") && !id.equals("java") && !id.equals("minecraft") && !id.startsWith("celestium")
                        && !id.equals("mixinextras")).sorted().toList());
        try (var world = openWorld()) {
            step("rates, normal digging", () -> checkRates(false));
            step("rates, 3x3 digging", () -> checkRates(true));
            step("placed blocks", this::checkPlaced);
            step("placed blocks, 3x3 digging", this::checkPlacedArea);
            step("real clicks", this::checkRealClicks);
            step("grass and paths", this::checkGrassAndPath);
            step("falling blocks", this::checkFalling);
            step("pistons", this::checkPistons);
            step("other breaks and placements", this::checkOtherBreaks);
            step("save while falling", this::prepareFallingSave);
        }
        try (var world = openWorld()) {
            step("after reopening", this::checkAfterReopen);
        }
        log("checks: " + checks + ", failed: " + failures.size());
        if (!failures.isEmpty()) {
            throw new AssertionError("Shovel bonus drops are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    private TestSingleplayerContext openWorld() {
        var world = save == null ? context.worldBuilder().create() : save.open();
        server = world.getServer();
        save = world.getWorldSave();
        run("gamerule spawn_mobs false", "gamerule random_tick_speed 0", "gamerule advance_time false", "time set 6000", "weather clear",
                "gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 4 true",
                "attribute @p minecraft:block_interaction_range base set 24", "forceload add -16 -16 16 16");
        context.waitTicks(40);
        return world;
    }

    // ---------- checks ----------

    private void checkRates(boolean area) {
        int[] found = new int[3];
        int dug = 0;
        while (dug < RATE_BLOCKS) {
            scene();
            int layer = onServer((player, level) -> {
                fillLayer(level, Blocks.DIRT);
                int before = countLayer(level, Blocks.DIRT);
                ItemStack shovel = new ItemStack(ModItems.CELESTIUM_SHOVEL);
                CelestiumShovelHelper.setAreaMiningEnabled(shovel, area);
                player.setItemSlot(EquipmentSlot.MAINHAND, shovel);
                if (area) {
                    // Nine 3x3 digs, centers 3 apart, cover the inner 9 by 9.
                    for (int x = -3; x <= 3; x += 3) {
                        for (int z = -3; z <= 3; z += 3) {
                            BlockPos center = new BlockPos(x, LAYER_Y, z);
                            CelestiumShovelManager.beginMiningSelection(player, center, Direction.UP);
                            player.gameMode.destroyBlock(center);
                        }
                    }
                } else {
                    for (BlockPos pos : layer()) {
                        player.gameMode.destroyBlock(pos);
                    }
                }
                return before - countLayer(level, Blocks.DIRT);
            });
            if (area && dug == 0) {
                check("scene: nine 3x3 digs break 81 blocks: " + layer, layer == 81);
            }
            if (!area && dug == 0) {
                check("scene: normal digging breaks the whole layer of 121: " + layer, layer == 121);
            }
            int[] bonus = bonus();
            for (int i = 0; i < 3; i++) {
                found[i] += bonus[i];
            }
            dug += layer;
            if (layer == 0) {
                check("scene: nothing was dug", false);
                return;
            }
        }
        String mode = area ? "3x3 digging" : "normal digging";
        log(mode + ": " + dug + " natural blocks gave " + found[0] + " raw gold, " + found[1] + " raw iron, " + found[2] + " diamonds");
        double gold = dug * 0.025D;
        double iron = dug * 0.015D;
        double diamond = dug * 0.003D;
        // Within about 4 standard deviations of the new rate and far below the old one (5% and 3%).
        check(mode + ": raw gold about 2.5% (" + found[0] + " for " + dug + ", expected " + Math.round(gold) + ")",
                Math.abs(found[0] - gold) <= 4.5D * Math.sqrt(gold));
        check(mode + ": raw iron about 1.5% (" + found[1] + ", expected " + Math.round(iron) + ")", Math.abs(found[1] - iron) <= 4.5D * Math.sqrt(iron));
        check(mode + ": diamond about 0.3% (" + found[2] + ", expected " + Math.round(diamond) + ")",
                found[2] >= 3 && Math.abs(found[2] - diamond) <= 5.0D * Math.sqrt(diamond));
    }

    private void checkPlaced() {
        int dug = 0;
        int bonus = 0;
        int marked = 0;
        int left = 0;
        for (int round = 0; round < 10; round++) {
            scene();
            int[] result = onServer((player, level) -> {
                int placed = 0;
                for (BlockPos pos : layer()) {
                    placed += place(player, level, new ItemStack(even(pos) ? Items.DIRT : Items.SAND), pos.below(), Direction.UP) ? 1 : 0;
                }
                int remembered = (int) layer().stream().filter(pos -> placed(level, pos)).count();
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
                for (BlockPos pos : layer()) {
                    player.gameMode.destroyBlock(pos);
                }
                int stillMarked = (int) layer().stream().filter(pos -> placed(level, pos)).count();
                return new int[]{placed, remembered, stillMarked};
            });
            dug += result[0];
            marked += result[1];
            left += result[2];
            bonus += bonus()[3];
        }
        check("scene: the player placed " + dug + " dirt and sand blocks", dug == 1210);
        check("every placed block is remembered: " + marked + " of " + dug, marked == dug);
        check("digging " + dug + " placed blocks gives no bonus drop: " + bonus + " (natural blocks: about " + Math.round(dug * 0.043D) + ")", bonus == 0);
        check("breaking a placed block forgets it: " + left + " still remembered", left == 0);
        check("no placed block is left anywhere: " + remembered(), remembered() == 0);
    }

    private void checkPlacedArea() {
        int placedBonus = 0;
        int mixedBonus = 0;
        int digs = 0;
        for (int round = 0; round < 30; round++) {
            boolean naturalCenters = round >= 10;
            scene();
            digs += onServer((player, level) -> {
                // The nine 3x3 digs cover the inner 9 by 9; with natural middles the world puts those, the player the rest.
                for (BlockPos pos : layer()) {
                    if (Math.abs(pos.getX()) > 4 || Math.abs(pos.getZ()) > 4) {
                        continue;
                    }
                    if (naturalCenters && centers().contains(pos)) {
                        level.setBlock(pos, Blocks.GRAVEL.defaultBlockState(), 3);
                    } else {
                        place(player, level, new ItemStack(Items.GRAVEL), pos.below(), Direction.UP);
                    }
                }
                ItemStack shovel = new ItemStack(ModItems.CELESTIUM_SHOVEL);
                CelestiumShovelHelper.setAreaMiningEnabled(shovel, true);
                player.setItemSlot(EquipmentSlot.MAINHAND, shovel);
                for (BlockPos center : centers()) {
                    CelestiumShovelManager.beginMiningSelection(player, center, Direction.UP);
                    player.gameMode.destroyBlock(center);
                }
                return naturalCenters ? 9 : 0;
            });
            int bonus = bonus()[3];
            if (naturalCenters) {
                mixedBonus += bonus;
            } else {
                placedBonus += bonus;
            }
        }
        check("3x3 digging of 810 placed gravel blocks gives no bonus drop: " + placedBonus, placedBonus == 0);
        // 180 natural middles: about 8 bonus drops; if the 1,440 placed blocks around them counted too, about 70.
        check("3x3 digging with a natural middle block: only the " + digs + " middles roll (" + mixedBonus + " drops, about "
                + Math.round(digs * 0.043D) + " expected)", mixedBonus >= 1 && mixedBonus <= 22);
        check("no placed block is left anywhere: " + remembered(), remembered() == 0);
    }

    /** A real right-click places dirt through the network, a real left-click with the shovel breaks it. */
    private void checkRealClicks() {
        scene();
        BlockPos target = new BlockPos(8, 100, 2);
        run("setblock 8 99 2 stone", "setblock 8 100 2 air", "item replace entity @a weapon.mainhand with dirt 4");
        // From the barrier at 8 100 0 the eye looks south and down onto the top of the stone 2 blocks ahead.
        run("tp @a 8.5 100 0.5 0 39");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(5);
        check("scene: a real right-click placed dirt", block(target).is(Blocks.DIRT));
        check("the real placement is remembered", server.computeOnServer(minecraft -> placed(minecraft.overworld(), target)));
        run("item replace entity @a weapon.mainhand with celestium:celestium_shovel");
        context.waitTicks(10);
        context.getInput().holdKey(options -> options.keyAttack);
        for (int waited = 0; waited < 60 && block(target).is(Blocks.DIRT); waited++) {
            context.waitTick();
        }
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(5);
        check("scene: a real left-click broke it", block(target).isAir());
        check("the real break forgets it", !server.computeOnServer(minecraft -> placed(minecraft.overworld(), target)));
        run("setblock 8 99 2 air", "kill @e[type=item]");
    }

    private void checkGrassAndPath() {
        int dug = 0;
        int bonus = 0;
        int grass = 0;
        int paths = 0;
        int marked = 0;
        for (int round = 0; round < 3; round++) {
            scene();
            onServer((player, level) -> {
                // Natural grass around a placed dirt square, so the grass can spread onto it.
                for (BlockPos pos : BlockPos.betweenClosed(-HALF - 1, LAYER_Y, -HALF - 1, HALF + 1, LAYER_Y, HALF + 1)) {
                    level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
                }
                for (BlockPos pos : layer()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    place(player, level, new ItemStack(Items.DIRT), pos.below(), Direction.UP);
                }
                return 0;
            });
            run("gamerule random_tick_speed 1000");
            int waited = 0;
            while (waited < 600 && server.computeOnServer(minecraft -> countLayer(minecraft.overworld(), Blocks.DIRT)) > 0) {
                context.waitTicks(10);
                waited += 10;
            }
            run("gamerule random_tick_speed 0");
            int[] result = onServer((player, level) -> {
                int grassBlocks = countLayer(level, Blocks.GRASS_BLOCK);
                // The west half becomes a path with the shovel's right-click, as a player does.
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
                for (BlockPos pos : layer()) {
                    if (pos.getX() < 0) {
                        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                                new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5D), Direction.UP, pos, false));
                    }
                }
                int pathBlocks = countLayer(level, Blocks.DIRT_PATH);
                int remembered = (int) layer().stream().filter(pos -> placed(level, pos)).count();
                // A natural grass block of the ring made into a path stays natural.
                BlockPos ring = new BlockPos(-HALF - 1, LAYER_Y, 0);
                player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(ring).relative(Direction.UP, 0.5D), Direction.UP, ring, false));
                int ringPath = level.getBlockState(ring).is(Blocks.DIRT_PATH) && !placed(level, ring) ? 1 : 0;
                level.setBlock(ring, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
                for (BlockPos pos : layer()) {
                    player.gameMode.destroyBlock(pos);
                }
                return new int[]{grassBlocks, pathBlocks, remembered, ringPath};
            });
            if (round == 0) {
                check("scene: grass spread over the placed dirt in " + waited + " ticks (" + result[0] + " of 121)", result[0] == 121);
                check("scene: the shovel made " + result[1] + " paths of 55", result[1] == 55);
                check("a natural grass block made into a path stays natural", result[3] == 1);
            }
            grass += result[0];
            paths += result[1];
            marked += result[2];
            dug += 121;
            bonus += bonus()[3];
        }
        check("placed dirt stays placed after it turned into grass (" + grass + ") or a path (" + paths + "): " + marked + " of " + dug,
                marked == dug);
        check("digging " + dug + " placed blocks turned into grass and paths gives no bonus drop: " + bonus, bonus == 0);
        check("no placed block is left anywhere: " + remembered(), remembered() == 0);
    }

    private void checkFalling() {
        int dug = 0;
        int bonus = 0;
        for (int round = 0; round < 2; round++) {
            scene();
            // The player puts sand and gravel on a glass roof at y 105; the roof goes, the blocks fall onto the floor.
            int placed = onServer((player, level) -> {
                for (BlockPos pos : layer()) {
                    level.setBlock(pos.atY(104), Blocks.GLASS.defaultBlockState(), 3);
                }
                int count = 0;
                for (BlockPos pos : layer()) {
                    count += place(player, level, new ItemStack(even(pos) ? Items.SAND : Items.GRAVEL), pos.atY(104), Direction.UP) ? 1 : 0;
                }
                return count;
            });
            boolean remembered = onServer((player, level) -> layer().stream().allMatch(pos -> placed(level, pos.atY(105))));
            run("fill -5 104 -5 5 104 5 air");
            context.waitTicks(60);
            int[] result = onServer((player, level) -> {
                int landed = (int) layer().stream().filter(pos -> CelestiumShovelHelper.isLooseEarthBlock(level.getBlockState(pos))).count();
                int markedBelow = (int) layer().stream().filter(pos -> placed(level, pos)).count();
                int markedAbove = (int) layer().stream().filter(pos -> placed(level, pos.atY(105))).count();
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
                for (BlockPos pos : layer()) {
                    player.gameMode.destroyBlock(pos);
                }
                return new int[]{landed, markedBelow, markedAbove};
            });
            if (round == 0) {
                check("scene: 121 sand and gravel blocks placed on the roof (" + placed + ") and remembered", placed == 121 && remembered);
                check("scene: all of them fell onto the floor: " + result[0], result[0] == 121);
                check("placed blocks are remembered where they land: " + result[1] + " of 121", result[1] == 121);
                check("and forgotten where they started: " + result[2] + " left", result[2] == 0);
            }
            dug += result[0];
            bonus += bonus()[3];
        }
        check("digging " + dug + " placed blocks that fell gives no bonus drop: " + bonus, bonus == 0);

        // Natural sand that falls onto a spot whose old mark stayed (the placed block there was removed without a player) clears it.
        scene();
        boolean[] result = new boolean[3];
        onServer((player, level) -> {
            BlockPos spot = new BlockPos(0, LAYER_Y, 0);
            place(player, level, new ItemStack(Items.DIRT), spot.below(), Direction.UP);
            result[0] = placed(level, spot);
            level.setBlock(spot, Blocks.AIR.defaultBlockState(), 3);
            result[1] = placed(level, spot);
            level.setBlock(spot.atY(105), Blocks.SAND.defaultBlockState(), 3);
            return 0;
        });
        context.waitTicks(60);
        boolean cleared = server.computeOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            return level.getBlockState(new BlockPos(0, LAYER_Y, 0)).is(Blocks.SAND) && !placed(level, new BlockPos(0, LAYER_Y, 0));
        });
        check("scene: an old mark stays when a placed block goes without a player", result[0] && result[1]);
        check("natural sand that lands there is natural", cleared);
        run("fill -5 99 -5 5 99 5 air");
    }

    private void checkPistons() {
        scene();
        // A row going east from x -5: piston, placed dirt, natural dirt, placed dirt, air.
        onServer((player, level) -> {
            level.setBlock(new BlockPos(-5, LAYER_Y, 0), Blocks.STICKY_PISTON.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, Direction.EAST), 3);
            place(player, level, new ItemStack(Items.DIRT), new BlockPos(-4, LAYER_Y - 1, 0), Direction.UP);
            level.setBlock(new BlockPos(-3, LAYER_Y, 0), Blocks.DIRT.defaultBlockState(), 3);
            place(player, level, new ItemStack(Items.DIRT), new BlockPos(-2, LAYER_Y - 1, 0), Direction.UP);
            return 0;
        });
        check("scene: the row is placed, natural, placed", marks(-4, -3, -2, -1).equals("PNPN"));
        run("setblock -6 99 0 redstone_block");
        context.waitTicks(10);
        check("scene: the piston pushed the row one block east", block(new BlockPos(-4, LAYER_Y, 0)).is(Blocks.PISTON_HEAD)
                && block(new BlockPos(-3, LAYER_Y, 0)).is(Blocks.DIRT) && block(new BlockPos(-2, LAYER_Y, 0)).is(Blocks.DIRT)
                && block(new BlockPos(-1, LAYER_Y, 0)).is(Blocks.DIRT));
        check("the marks moved with the pushed blocks: " + marks(-4, -3, -2, -1), marks(-4, -3, -2, -1).equals("NPNP"));
        run("setblock -6 99 0 air");
        context.waitTicks(10);
        check("scene: the sticky piston pulled the first block back", block(new BlockPos(-4, LAYER_Y, 0)).is(Blocks.DIRT)
                && block(new BlockPos(-3, LAYER_Y, 0)).isAir());
        check("the mark came back with the pulled block: " + marks(-4, -3, -2, -1), marks(-4, -3, -2, -1).equals("PNNP"));
        onServer((player, level) -> {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
            for (int x = -4; x <= -1; x++) {
                player.gameMode.destroyBlock(new BlockPos(x, LAYER_Y, 0));
            }
            return 0;
        });
        check("no placed block is left anywhere: " + remembered(), remembered() == 0);
        run("setblock -5 99 0 air", "kill @e[type=item]");
    }

    private void checkOtherBreaks() {
        scene();
        boolean[] result = onServer((player, level) -> {
            BlockPos hand = new BlockPos(0, LAYER_Y, 0);
            BlockPos creative = new BlockPos(1, LAYER_Y, 0);
            BlockPos covered = new BlockPos(2, LAYER_Y, 0);
            BlockPos stone = new BlockPos(3, LAYER_Y, 0);
            for (BlockPos pos : List.of(hand, creative, covered)) {
                place(player, level, new ItemStack(Items.DIRT), pos.below(), Direction.UP);
            }
            place(player, level, new ItemStack(Items.STONE), stone.below(), Direction.UP);
            boolean[] out = new boolean[5];
            out[0] = placed(level, hand) && placed(level, creative) && placed(level, covered);
            out[1] = !placed(level, stone);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.gameMode.destroyBlock(hand);
            out[2] = level.getBlockState(hand).isAir() && !placed(level, hand);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
            player.gameMode.destroyBlock(creative);
            out[3] = level.getBlockState(creative).isAir() && !placed(level, creative);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            // The block goes without a player (the mark stays), then the player puts stone there: the spot is no longer placed earth.
            level.setBlock(covered, Blocks.AIR.defaultBlockState(), 3);
            place(player, level, new ItemStack(Items.STONE), covered.below(), Direction.UP);
            out[4] = level.getBlockState(covered).is(Blocks.STONE) && !placed(level, covered);
            return out;
        });
        check("scene: placed dirt is remembered", result[0]);
        check("placed stone is not", result[1]);
        check("breaking placed dirt by hand forgets it", result[2]);
        check("breaking placed dirt in Creative forgets it", result[3]);
        check("placing another block on an old mark clears it", result[4]);
        run("fill -5 99 -5 5 99 5 air", "kill @e[type=item]");
    }

    /** Placed sand starts to fall and is frozen in the air; the world is saved and opened again before it lands. */
    private void prepareFallingSave() {
        scene();
        onServer((player, level) -> {
            level.setBlock(new BlockPos(0, 104, 0), Blocks.GLASS.defaultBlockState(), 3);
            place(player, level, new ItemStack(Items.SAND), new BlockPos(0, 104, 0), Direction.UP);
            level.setBlock(new BlockPos(0, 104, 0), Blocks.AIR.defaultBlockState(), 3);
            // Placed clay that only lies there: its mark must be saved with the world.
            place(player, level, new ItemStack(Items.CLAY), new BlockPos(2, LAYER_Y - 1, 0), Direction.UP);
            return 0;
        });
        context.waitTicks(4);
        boolean frozen = onServer((player, level) -> {
            List<FallingBlockEntity> falling = level.getEntitiesOfClass(FallingBlockEntity.class, DROPS);
            falling.forEach(entity -> {
                entity.setNoGravity(true);
                entity.setDeltaMovement(Vec3.ZERO);
            });
            return falling.size() == 1 && falling.getFirst().getY() > LAYER_Y + 2;
        });
        check("scene: placed sand is falling and stopped in the air before the save", frozen);
        check("the falling sand carries its mark", onServer((player, level) -> level.getEntitiesOfClass(FallingBlockEntity.class, DROPS).stream()
                .anyMatch(entity -> Boolean.TRUE.equals(entity.getAttached(playerPlaced())))));
    }

    private void checkAfterReopen() {
        boolean carried = onServer((player, level) -> {
            List<FallingBlockEntity> falling = level.getEntitiesOfClass(FallingBlockEntity.class, DROPS);
            falling.forEach(entity -> entity.setNoGravity(false));
            return falling.size() == 1 && Boolean.TRUE.equals(falling.getFirst().getAttached(playerPlaced()));
        });
        check("after save and reopen the falling sand still carries its mark", carried);
        context.waitTicks(60);
        BlockPos landing = new BlockPos(0, LAYER_Y, 0);
        check("scene: it landed", block(landing).is(Blocks.SAND));
        check("and is remembered as placed where it landed", server.computeOnServer(minecraft -> placed(minecraft.overworld(), landing)));

        BlockPos clay = new BlockPos(2, LAYER_Y, 0);
        check("placed clay is still remembered after save and reopen", block(clay).is(Blocks.CLAY)
                && server.computeOnServer(minecraft -> placed(minecraft.overworld(), clay)));
        int bonus = onServer((player, level) -> {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
            player.gameMode.destroyBlock(landing);
            player.gameMode.destroyBlock(clay);
            return 0;
        });
        check("no placed block is left anywhere: " + remembered(), remembered() == 0);
    }

    // ---------- helpers ----------

    private void scene() {
        run("fill -12 95 -12 12 110 12 air", "fill -12 98 -12 12 98 12 stone", "setblock 8 99 0 barrier", "kill @e[type=item]",
                "kill @e[type=falling_block]", "tp @a 8.5 100 0.5 90 30", "gamemode survival @a");
        context.waitTicks(5);
        // Old marks of earlier scenes must not stay: every scene ends with all its placed blocks dug, so the set is empty.
    }

    private static void fillLayer(ServerLevel level, Block block) {
        for (BlockPos pos : layer()) {
            level.setBlock(pos, block.defaultBlockState(), 3);
        }
    }

    private static int countLayer(ServerLevel level, Block block) {
        return (int) layer().stream().filter(pos -> level.getBlockState(pos).is(block)).count();
    }

    private static List<BlockPos> layer() {
        List<BlockPos> positions = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(-HALF, LAYER_Y, -HALF, HALF, LAYER_Y, HALF)) {
            positions.add(pos.immutable());
        }
        return positions;
    }

    private static List<BlockPos> centers() {
        List<BlockPos> centers = new ArrayList<>();
        for (int x = -3; x <= 3; x += 3) {
            for (int z = -3; z <= 3; z += 3) {
                centers.add(new BlockPos(x, LAYER_Y, z));
            }
        }
        return centers;
    }

    private static boolean even(BlockPos pos) {
        return ((pos.getX() + pos.getZ()) & 1) == 0;
    }

    /** Places the stack against a face like a real right-click (BlockItem.place), with the stack in the main hand. */
    private static boolean place(ServerPlayer player, ServerLevel level, ItemStack stack, BlockPos against, Direction face) {
        ItemStack held = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(against).relative(face, 0.5D), face, against, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        return !level.getBlockState(against.relative(face)).isAir();
    }

    private static boolean placed(ServerLevel level, BlockPos pos) {
        return CelestiumPlacedEarthState.get(level).isPlayerPlaced(pos);
    }

    private int remembered() {
        return server.computeOnServer(minecraft -> CelestiumPlacedEarthState.get(minecraft.overworld()).size());
    }

    /** P for a remembered spot, N for a natural one, from x {@code xs} along z 0. */
    private String marks(int... xs) {
        return server.computeOnServer(minecraft -> {
            StringBuilder marks = new StringBuilder();
            for (int x : xs) {
                marks.append(placed(minecraft.overworld(), new BlockPos(x, LAYER_Y, 0)) ? 'P' : 'N');
            }
            return marks.toString();
        });
    }

    /** Raw gold, raw iron, diamonds and their sum on the ground, then removes all items. */
    private int[] bonus() {
        return server.computeOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            int[] found = new int[4];
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, DROPS)) {
                ItemStack stack = entity.getItem();
                int slot = stack.is(Items.RAW_GOLD) ? 0 : stack.is(Items.RAW_IRON) ? 1 : stack.is(Items.DIAMOND) ? 2 : -1;
                if (slot >= 0) {
                    found[slot] += stack.getCount();
                    found[3] += stack.getCount();
                }
                entity.discard();
            }
            return found;
        });
    }

    @SuppressWarnings("unchecked")
    private static AttachmentType<Boolean> playerPlaced() {
        return (AttachmentType<Boolean>) read(CelestiumShovelManager.class, null, "PLAYER_PLACED");
    }

    private BlockState block(BlockPos pos) {
        return server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(pos));
    }

    private <T> T onServer(BiFunction<ServerPlayer, ServerLevel, T> action) {
        return server.computeOnServer(minecraft -> action.apply(player(minecraft), minecraft.overworld()));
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
        }
    }

    private void log(String text) {
        System.out.println("SHOVEL " + text);
    }

    private void check(String name, boolean passed) {
        checks++;
        System.out.println("SHOVEL " + (passed ? "PASS " : "FAIL ") + name);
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
