package net.inklinggamer.celestium.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TorchflowerCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/**
 * Phase 10 of 1.3: the slam targets (Trial Chamber, Ancient City below Y 0, Nether Fortress), the hoe for all crops, the glide boost
 * of the Elytra Chestplate with the leggings, and the two new advancements.
 */
public final class SlamHoeGlideClientGameTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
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
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "gamerule advance_time false", "time set 6000", "weather clear", "gamerule show_advancement_messages false",
                    "gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 4 true", "forceload add -32 -32 32 32");
            context.waitTicks(40);
            step("glide boost", this::checkGlideBoost);
            step("glide boost needs both pieces", this::checkGlideBoostNeeds);
            step("frequent flyer", this::checkFrequentFlyer);
            step("hoe on every crop", this::checkHoeCrops);
            step("growth aura", this::checkGrowthAura);
            step("slam without a structure", this::checkSlamNotFound);
        }
        // Structures exist only in a normal world.
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> settings.setSeed("celestium")).create()) {
            server = world.getServer();
            run("gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamemode survival @a", "effect give @a resistance infinite 4 true",
                    "effect give @a saturation infinite 4 true", "effect give @a fire_resistance infinite 0 true");
            context.waitTicks(60);
            step("slam targets", this::checkSlamTargets);
        }
        log("checks: " + checks + ", failed: " + failures.size());
        if (!failures.isEmpty()) {
            throw new AssertionError("Slam, hoe or glide are wrong:\n - " + String.join("\n - ", failures));
        }
    }

    // ---------- slam ----------

    /** Flat world: no structures, so below Y 0 the slam finds no Ancient City and says so. */
    private void checkSlamNotFound() {
        run("advancement revoke @a only celestium:celestium/sounding_the_depths", "clear @a",
                "fill -3 -60 -3 3 -55 3 air", "fill -3 -61 -3 3 -61 3 stone", "tp @a 0.5 -60 0.5 0 90");
        context.waitTicks(20);
        run("item replace entity @a weapon.mainhand with celestium:celestium_shovel");
        resetSlamCooldown();
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.empty()));
        slam();
        String message = overlayMessage();
        check("below Y 0 without an Ancient City: \"" + message + "\"", message.replaceAll("§.", "").equals("No Ancient City found nearby"));
        check("no beam and no advancement then", markerTarget() == null && !done("sounding_the_depths"));
        run("clear @a");
    }

    /** Normal world: real slams above Y 0, at Y 0, at Y -1, deep below, and in the Nether, each against the game's own structure search. */
    private void checkSlamTargets() {
        run("advancement revoke @a only celestium:celestium/x_marks_the_chamber", "advancement revoke @a only celestium:celestium/sounding_the_depths");
        slamAndCompare("overworld", 200, CelestiumSlamTarget.TRIAL_CHAMBER, BuiltinStructures.TRIAL_CHAMBERS);
        check("a Trial Chamber gives X Marks the Chamber, not Sounding the Depths", done("x_marks_the_chamber") && !done("sounding_the_depths"));
        run("advancement revoke @a only celestium:celestium/x_marks_the_chamber");
        slamAndCompare("overworld", 0, CelestiumSlamTarget.TRIAL_CHAMBER, BuiltinStructures.TRIAL_CHAMBERS);
        run("advancement revoke @a only celestium:celestium/x_marks_the_chamber");
        slamAndCompare("overworld", -1, CelestiumSlamTarget.ANCIENT_CITY, BuiltinStructures.ANCIENT_CITY);
        check("an Ancient City gives Sounding the Depths, not X Marks the Chamber", done("sounding_the_depths") && !done("x_marks_the_chamber"));
        slamAndCompare("overworld", -40, CelestiumSlamTarget.ANCIENT_CITY, BuiltinStructures.ANCIENT_CITY);
        // In a cave the rock hides the beam; the label still shows the way.
        BlockPos city = markerPos();
        run("tp @a 0.5 -40 0.5 " + (float) Math.toDegrees(Math.atan2(-(city.getX() + 0.5D), city.getZ() + 0.5D)) + " 0");
        context.waitTicks(20);
        GameVersion.takeScreenshot(context, "phase10-slam-ancient-city-cave");
        run("advancement revoke @a only celestium:celestium/sounding_the_depths", "advancement revoke @a only celestium:celestium/x_marks_the_chamber");
        slamAndCompare("the_nether", 70, CelestiumSlamTarget.NETHER_FORTRESS, BuiltinStructures.FORTRESS);
        check("a Nether Fortress gives no advancement", !done("sounding_the_depths") && !done("x_marks_the_chamber"));
        slamAndCompare("the_nether", 110, CelestiumSlamTarget.NETHER_FORTRESS, BuiltinStructures.FORTRESS);
        run("execute in minecraft:overworld run tp @a 0.5 200 0.5", "clear @a");
        context.waitTicks(20);
        // The search runs on the server thread, so it must stay quick where no structure was looked up before.
        for (Object[] far : new Object[][] {{"overworld", new BlockPos(30_000, 100, -30_000), BuiltinStructures.TRIAL_CHAMBERS},
                {"overworld", new BlockPos(-30_000, -40, 30_000), BuiltinStructures.ANCIENT_CITY}, {"the_nether", new BlockPos(6_000, 70, 6_000), BuiltinStructures.FORTRESS}}) {
            @SuppressWarnings("unchecked")
            ResourceKey<Structure> structure = (ResourceKey<Structure>) far[2];
            long millis = server.computeOnServer(minecraft -> {
                ServerLevel level = minecraft.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace((String) far[0])));
                HolderSet<Structure> set = HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(structure));
                long start = System.nanoTime();
                level.getChunkSource().getGenerator().findNearestMapStructure(level, set, (BlockPos) far[1], 512, false);
                return (System.nanoTime() - start) / 1_000_000L;
            });
            check("a first search for the " + structure.identifier().getPath() + " far away takes " + millis + " ms, under 250", millis < 250L);
        }
    }

    private void slamAndCompare(String dimension, int standY, CelestiumSlamTarget expected, ResourceKey<Structure> structure) {
        String in = "execute in minecraft:" + dimension + " run ";
        run(in + "forceload add -4 -4 4 4");
        context.waitTicks(20);
        // A closed room, so no lava or water can flow in.
        run(in + "fill -4 " + (standY - 2) + " -4 4 " + (standY + 5) + " 4 stone", in + "fill -3 " + standY + " -3 3 " + (standY + 4) + " 3 air",
                in + "tp @a 0.5 " + standY + " 0.5 0 90", "item replace entity @a weapon.mainhand with celestium:celestium_shovel");
        context.waitTicks(30);
        String where = dimension + " at Y " + standY;
        check("scene: standing in the " + where, server.computeOnServer(minecraft -> player(minecraft).onGround() && player(minecraft).getBlockY() == standY));
        resetSlamCooldown();
        context.runOnClient(client -> CelestiumShovelClient.syncTrialChamberMarker(BlockPos.ZERO, Identifier.withDefaultNamespace(dimension), 0));
        context.waitTicks(2);
        slam();
        context.waitTicks(5);
        long[] nanos = new long[1];
        BlockPos found = server.computeOnServer(minecraft -> {
            ServerLevel level = minecraft.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace(dimension)));
            HolderSet<Structure> set = HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(structure));
            long start = System.nanoTime();
            var pair = level.getChunkSource().getGenerator().findNearestMapStructure(level, set, new BlockPos(0, standY, 0), 512, false);
            nanos[0] = System.nanoTime() - start;
            return pair == null ? null : pair.getFirst();
        });
        log("search " + where + ": " + found + " in " + nanos[0] / 1_000_000 + " ms");
        Identifier target = markerTarget();
        BlockPos marker = markerPos();
        check("the slam in the " + where + " shows the " + expected + " (" + target + ")", expected.id().equals(target));
        check("at the nearest " + structure.identifier().getPath() + " of the game's own search (" + marker + ", " + found + ")", found != null && found.equals(marker));
        if (target != null && marker != null) {
            long blocks = Math.round(Math.hypot(marker.getX() + 0.5D, marker.getZ() + 0.5D));
            String label = context.computeOnClient(client -> Component.translatable("hud.celestium.slam_target_distance",
                    CelestiumSlamTarget.displayName(target), blocks).getString());
            String name = switch (expected) {
                case TRIAL_CHAMBER -> "Trial Chamber";
                case ANCIENT_CITY -> "Ancient City";
                case NETHER_FORTRESS -> "Nether Fortress";
            };
            check("the label names it: \"" + label + "\"", label.equals(name + " · " + blocks + " blocks"));
        }
        check("the slam keeps its 30 s cooldown", slamCooldown() > 540);
    }

    /** Jumps, sneaks, attacks, and keeps holding the button for half a second after landing (as in GameplayFixes). */
    private void slam() {
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitTicks(2);
        check("scene: the slam is armed", context.computeOnClient(client -> (boolean) read(CelestiumShovelClient.class, null, "slamArmHeld")));
        context.waitFor(client -> client.player.onGround());
        context.waitTicks(10);
        context.getInput().releaseKey(options -> options.keyAttack);
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(3);
    }

    private Identifier markerTarget() {
        return context.computeOnClient(client -> (Identifier) read(CelestiumShovelClient.class, null, "slamTarget"));
    }

    private BlockPos markerPos() {
        return context.computeOnClient(client -> (BlockPos) read(CelestiumShovelClient.class, null, "slamMarkerPos"));
    }

    private int slamCooldown() {
        return server.computeOnServer(minecraft -> CelestiumShovelManager.getSlamCooldown(player(minecraft)));
    }

    @SuppressWarnings("unchecked")
    private void resetSlamCooldown() {
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            player.setAttached((AttachmentType<Long>) read(CelestiumShovelManager.class, null, "LAST_SLAM"), player.level().getGameTime() - 100_000L);
        });
        context.waitTicks(2);
    }

    private String overlayMessage() {
        return context.computeOnClient(client -> ((Component) read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "overlayMessageString")).getString());
    }

    // ---------- hoe ----------

    private static final BlockPos CENTER = new BlockPos(0, 101, 0);

    private void checkHoeCrops() {
        hoeCase("wheat", "farmland", "wheat[age=7]", null, 0, state -> state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) == 0, Items.WHEAT, 9, 9);
        hoeCase("torchflower", "farmland", "torchflower", Items.TORCHFLOWER_SEEDS, 9,
                state -> state.is(Blocks.TORCHFLOWER_CROP) && state.getValue(TorchflowerCropBlock.AGE) == 0, Items.TORCHFLOWER, 9, 9);
        hoeCase("torchflower without seeds", "farmland", "torchflower", null, 0, BlockState::isAir, Items.TORCHFLOWER, 9, 9);
        check("the farmland stays under it", count(Blocks.FARMLAND, 100) == 9);
        hoeCase("a torchflower on grass", "grass_block", "torchflower", Items.TORCHFLOWER_SEEDS, 9, state -> state.is(Blocks.TORCHFLOWER), Items.TORCHFLOWER, 0, 0);
        hoeCase("nether wart", "soul_sand", "nether_wart[age=3]", null, 0,
                state -> state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) == 0, Items.NETHER_WART, 9, 9);
        hoeCase("a modded crop in minecraft:crops", "farmland", "celestium_vision_test:test_crop[age=7]", TestCrops.testSeeds, 9,
                state -> state.is(TestCrops.testCrop) && ((CropBlock) TestCrops.testCrop).getAge(state) == 0, null, 0, 9);
        hoeCase("a modded crop without the tag", "farmland", "celestium_vision_test:untagged_crop[age=7]", TestCrops.untaggedSeeds, 9,
                state -> state.is(TestCrops.untaggedCrop) && ((CropBlock) TestCrops.untaggedCrop).getAge(state) == 7, null, 0, 0);
        checkPitcher();
        checkCocoa();
        checkBerries();
    }

    /** A 3x3 of {@code crop} on {@code support}, a click on the middle, then the blocks, the drops, the seeds used and the durability used. */
    private void hoeCase(String name, String support, String crop, Item seed, int seeds, java.util.function.Predicate<BlockState> after,
                         Item drop, int minimumDrops, int harvested) {
        hoeScene();
        run("fill -1 100 -1 1 100 1 " + support, "fill -1 101 -1 1 101 1 " + crop);
        if (seed != null) {
            // Not in the hand: the click puts the hoe there.
            onServer((player, level) -> { player.getInventory().setItem(9, new ItemStack(seed, seeds)); return null; });
        }
        context.waitTicks(2);
        int used = useHoe(CENTER);
        int same = onServer((player, level) -> (int) BlockPos.betweenClosedStream(-1, 101, -1, 1, 101, 1).filter(pos -> after.test(level.getBlockState(pos))).count());
        check(name + ": all 9 as expected after the click (" + same + ")", same == 9);
        check(name + ": " + harvested + " durability used (" + used + ")", used == harvested);
        if (drop != null) {
            int dropped = drops(drop);
            check(name + ": dropped " + dropped + " " + BuiltInRegistries.ITEM.getKey(drop).getPath() + ", at least " + minimumDrops, dropped >= minimumDrops);
        }
        if (seed != null) {
            int left = onServer((player, level) -> player.getInventory().countItem(seed));
            check(name + ": " + (harvested > 0 ? "took one seed per crop from the inventory" : "took no seed") + " (" + left + " of " + seeds + " left)",
                    left == seeds - (harvested > 0 ? 9 : 0));
        }
    }

    private void checkPitcher() {
        hoeScene();
        run("fill -1 100 -1 1 100 1 farmland");
        onServer((player, level) -> {
            for (BlockPos pos : BlockPos.betweenClosed(-1, 101, -1, 1, 101, 1)) {
                BlockState lower = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 4).setValue(PitcherCropBlock.HALF, DoubleBlockHalf.LOWER);
                level.setBlock(pos, lower, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                level.setBlock(pos.above(), lower.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            player.getInventory().setItem(9, new ItemStack(Items.PITCHER_POD, 9));
            return null;
        });
        context.waitTicks(2);
        int used = useHoe(CENTER.above());
        boolean replanted = onServer((player, level) -> BlockPos.betweenClosedStream(-1, 101, -1, 1, 101, 1).allMatch(pos -> {
            BlockState state = level.getBlockState(pos);
            return state.is(Blocks.PITCHER_CROP) && state.getValue(PitcherCropBlock.AGE) == 0 && state.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.LOWER
                    && level.getBlockState(pos.above()).isAir();
        }));
        check("pitcher plant (click on the top half): all 9 replanted as a bulb, the tops gone", replanted && used == 9);
        int plants = drops(Items.PITCHER_PLANT);
        int pods = onServer((player, level) -> player.getInventory().countItem(Items.PITCHER_POD));
        check("pitcher plant: 9 plants dropped (" + plants + "), 9 pods used (" + pods + " left)", plants == 9 && pods == 0);
    }

    private void checkCocoa() {
        hoeScene();
        // Jungle logs at z 1, pods on their north side face south. The east pod is not ripe.
        run("fill -1 101 1 1 101 1 jungle_log", "fill -1 101 0 0 101 0 cocoa[facing=south,age=2]", "setblock 1 101 0 cocoa[facing=south,age=1]");
        context.waitTicks(2);
        int used = useHoe(new BlockPos(0, 101, 0));
        boolean replanted = onServer((player, level) -> BlockPos.betweenClosedStream(-1, 101, 0, 0, 101, 0).allMatch(pos -> {
            BlockState state = level.getBlockState(pos);
            return state.is(Blocks.COCOA) && state.getValue(CocoaBlock.AGE) == 0 && state.getValue(CocoaBlock.FACING) == Direction.SOUTH;
        }));
        boolean young = onServer((player, level) -> level.getBlockState(new BlockPos(1, 101, 0)).getValue(CocoaBlock.AGE) == 1);
        int beans = drops(Items.COCOA_BEANS);
        check("cocoa: the 2 ripe pods replanted facing the log, the young one left (" + used + " used)", replanted && young && used == 2);
        check("cocoa: 2 x 3 beans minus 2 for replanting (" + beans + ")", beans == 4);
    }

    /** A real right-click: the bush takes the click before the item, so the hoe needs its own hook. */
    private void checkBerries() {
        for (boolean dormant : new boolean[] {false, true}) {
            hoeScene();
            run("fill -1 100 -1 1 100 1 grass_block", "fill -1 101 -1 1 101 1 sweet_berry_bush[age=3]",
                    "setblock -1 101 -1 sweet_berry_bush[age=2]", "setblock 1 101 1 sweet_berry_bush[age=1]");
            int damage = dormant ? ModItems.CELESTIUM_HOE.getDefaultInstance().getMaxDamage() - 1 : 0;
            run("fill 0 101 2 0 103 2 stone", "item replace entity @a weapon.mainhand with celestium:celestium_hoe[damage=" + damage + "]");
            // On a pillar outside the field, looking steeply down past the near row onto the middle bush.
            run("tp @a 0.5 104 2.5 180 64");
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(5);
            int picked = onServer((player, level) -> (int) BlockPos.betweenClosedStream(-1, 101, -1, 1, 101, 1)
                    .filter(pos -> level.getBlockState(pos).getValue(SweetBerryBushBlock.AGE) == 1).count());
            int used = onServer((player, level) -> player.getMainHandItem().getDamageValue()) - damage;
            int berries = drops(Items.SWEET_BERRIES);
            if (dormant) {
                check("a dormant hoe picks only the clicked bush, like a hand (" + picked + " at age 1, " + used + " used)", picked == 2 && used == 0 && berries >= 2);
            } else {
                check("sweet berries: one real click picks all 8 ripe bushes (" + picked + " at age 1, " + used + " used)", picked == 9 && used == 8);
                check("sweet berries: " + berries + " berries dropped", berries >= 16);
            }
        }
        run("clear @a");
    }

    private void checkGrowthAura() {
        hoeScene();
        run("item replace entity @a weapon.mainhand with celestium:celestium_hoe", "tp @a 0.5 101 3.5 180 0");
        context.waitTicks(5);
        Map<String, Boolean> expected = new java.util.LinkedHashMap<>();
        expected.put("wheat at age 3", true);
        expected.put("ripe wheat", false);
        expected.put("torchflower seedling", true);
        expected.put("torchflower flower", false);
        expected.put("pitcher bulb", true);
        expected.put("ripe pitcher", false);
        expected.put("pitcher top", false);
        expected.put("young cocoa", true);
        expected.put("ripe cocoa", false);
        expected.put("berry bush at age 0", true);
        expected.put("berry bush at age 2", true);
        expected.put("full berry bush", false);
        expected.put("young nether wart", true);
        expected.put("ripe nether wart", false);
        expected.put("melon stem at age 7", true);
        expected.put("pumpkin stem at age 0", true);
        expected.put("attached melon stem", false);
        expected.put("tagged modded crop at age 3", true);
        expected.put("ripe tagged modded crop", false);
        expected.put("untagged modded crop", false);
        expected.put("grass block", false);
        expected.put("sugar cane", false);
        expected.put("oak sapling", false);
        Map<String, Boolean> actual = onServer((player, level) -> {
            Map<String, BlockState> states = new java.util.LinkedHashMap<>();
            states.put("wheat at age 3", Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
            states.put("ripe wheat", Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
            states.put("torchflower seedling", Blocks.TORCHFLOWER_CROP.defaultBlockState());
            states.put("torchflower flower", Blocks.TORCHFLOWER.defaultBlockState());
            states.put("pitcher bulb", Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 2));
            states.put("ripe pitcher", Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 4));
            states.put("pitcher top", Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 3).setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER));
            states.put("young cocoa", Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 1));
            states.put("ripe cocoa", Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 2));
            states.put("berry bush at age 0", Blocks.SWEET_BERRY_BUSH.defaultBlockState());
            states.put("berry bush at age 2", Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2));
            states.put("full berry bush", Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
            states.put("young nether wart", Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 1));
            states.put("ripe nether wart", Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3));
            states.put("melon stem at age 7", Blocks.MELON_STEM.defaultBlockState().setValue(StemBlock.AGE, 7));
            states.put("pumpkin stem at age 0", Blocks.PUMPKIN_STEM.defaultBlockState());
            states.put("attached melon stem", Blocks.ATTACHED_MELON_STEM.defaultBlockState());
            states.put("tagged modded crop at age 3", ((CropBlock) TestCrops.testCrop).getStateForAge(3));
            states.put("ripe tagged modded crop", ((CropBlock) TestCrops.testCrop).getStateForAge(7));
            states.put("untagged modded crop", ((CropBlock) TestCrops.untaggedCrop).getStateForAge(3));
            states.put("grass block", Blocks.GRASS_BLOCK.defaultBlockState());
            states.put("sugar cane", Blocks.SUGAR_CANE.defaultBlockState());
            states.put("oak sapling", Blocks.OAK_SAPLING.defaultBlockState());
            Map<String, Boolean> result = new java.util.LinkedHashMap<>();
            states.forEach((name, state) -> result.put(name, CelestiumHoeManager.shouldApplyGrowthBoost(level, CENTER, state)));
            return result;
        });
        expected.forEach((name, boosted) -> check("growth aura " + (boosted ? "boosts " : "leaves alone ") + name, actual.get(name) == boosted));
        check("nothing is boosted 60 blocks away", !onServer((player, level) -> CelestiumHoeManager.shouldApplyGrowthBoost(level, new BlockPos(60, 101, 0),
                Blocks.SWEET_BERRY_BUSH.defaultBlockState())));

        // Real growth: 25 berry bushes by the player and 25 out of reach at x 80, with fast random ticks
        // (about 2 random ticks per bush, so few bushes get none; without the aura a tick grows a bush one time in 5).
        run("fill 78 100 -2 82 100 2 grass_block", "fill -2 100 -2 2 100 2 grass_block", "fill 78 101 -2 82 101 2 sweet_berry_bush", "fill -2 101 -2 2 101 2 sweet_berry_bush",
                "fill 78 102 -2 82 110 2 air", "gamerule random_tick_speed 100");
        context.waitTicks(80);
        run("gamerule random_tick_speed 3");
        int near = onServer((player, level) -> BlockPos.betweenClosedStream(-2, 101, -2, 2, 101, 2).mapToInt(pos -> level.getBlockState(pos).getValue(SweetBerryBushBlock.AGE)).sum());
        int far = onServer((player, level) -> BlockPos.betweenClosedStream(78, 101, -2, 82, 101, 2).mapToInt(pos -> level.getBlockState(pos).getValue(SweetBerryBushBlock.AGE)).sum());
        check("berry bushes near the hoe really grow faster (ages " + near + " near, " + far + " far, of 75)", near >= 2 * far + 20);
        run("fill 78 100 -2 82 101 2 air", "clear @a");
    }

    private void hoeScene() {
        run("fill -6 101 -6 6 106 6 air", "fill -6 98 -6 6 100 6 stone", "kill @e[type=item]", "gamemode survival @a", "clear @a", "tp @a 0.5 101 4.5 180 0");
        context.waitTicks(3);
    }

    /** Right-clicks the block with a fresh hoe on the server like a player (UseBlockCallback, the block, then the item) and returns the durability used. */
    private int useHoe(BlockPos pos) {
        return onServer((player, level) -> {
            ItemStack hoe = new ItemStack(ModItems.CELESTIUM_HOE);
            player.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            player.gameMode.useItemOn(player, level, hoe, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            return player.getMainHandItem().getDamageValue();
        });
    }

    /** Counts the item on the ground around the scene, then removes all items. */
    private int drops(Item item) {
        context.waitTicks(2);
        return onServer((player, level) -> {
            int count = 0;
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(-8, 95, -8, 9, 110, 9))) {
                if (entity.getItem().is(item)) {
                    count += entity.getItem().getCount();
                }
                entity.discard();
            }
            return count;
        });
    }

    private int count(Block block, int y) {
        return onServer((player, level) -> (int) BlockPos.betweenClosedStream(-1, y, -1, 1, y, 1).filter(pos -> level.getBlockState(pos).is(block)).count());
    }

    // ---------- glide boost ----------

    private void checkGlideBoost() {
        wearGlideSet("celestium:celestium_elytra_chestplate", "celestium:celestium_leggings");
        check("scene: gliding", startGlide());
        check("the press that starts the glide does not boost", glideBoosts() == 0 && !onCooldown());
        context.waitTicks(10);
        Vec3 before = clientVelocity();
        float yaw = context.computeOnClient(client -> client.player.getYRot());
        tapJump();
        context.waitTicks(2);
        Vec3 after = clientVelocity();
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        double gained = horizontal(after).dot(forward) - horizontal(before).dot(forward);
        check("jump while gliding pushes forward (" + fmt(horizontal(before).length()) + " to " + fmt(horizontal(after).length()) + " blocks per tick)", gained > 0.6D);
        check("the boost counts for the flight", glideBoosts() == 1);
        check("it starts the double jump cooldown", onCooldown());
        long bar = context.computeOnClient(client -> (long) read(CelestiumThrustCooldownHud.class, null, "cooldownDurationMs"));
        check("the double jump bar shows it (" + bar + " ms)", bar == 3000L);
        context.waitTicks(10);
        Vec3 slow = clientVelocity();
        tapJump();
        context.waitTicks(2);
        check("no second boost during the 3 s cooldown", glideBoosts() == 1 && clientVelocity().length() <= slow.length() + 0.1D);
        context.waitTicks(55);
        check("after 3 s it works again", glideAndBoost() == 2);
        land();
        check("landing ends the flight and its count", glideBoosts() == 0);
    }

    private void checkGlideBoostNeeds() {
        for (String[] set : new String[][] {
                {"minecraft:elytra", "celestium:celestium_leggings", "a vanilla Elytra"},
                {"celestium:celestium_elytra_chestplate", "minecraft:netherite_leggings", "without the leggings"},
                {"celestium:celestium_elytra_chestplate", "celestium:celestium_leggings[damage=" + (1125 - 1) + "]", "with dormant leggings"}}) {
            wearGlideSet(set[0], set[1]);
            check("scene: gliding " + set[2], startGlide());
            context.waitTicks(10);
            tapJump();
            context.waitTicks(3);
            check("no boost " + set[2], glideBoosts() == 0 && !onCooldown());
            land();
        }
        wearGlideSet("celestium:celestium_elytra_chestplate", "celestium:celestium_leggings");
        run("gamemode creative @a");
        context.waitTicks(5);
        check("scene: gliding in Creative", startGlide());
        context.waitTicks(10);
        tapJump();
        context.waitTicks(3);
        check("no boost in Creative", glideBoosts() == 0);
        land();
        run("gamemode survival @a");
        context.waitTicks(5);
    }

    private void checkFrequentFlyer() {
        wearGlideSet("celestium:celestium_elytra_chestplate", "celestium:celestium_leggings");
        run("advancement revoke @a only celestium:celestium/frequent_flyer");
        check("scene: gliding", startGlide());
        for (int boost = 1; boost <= 9; boost++) {
            glideAndBoost();
        }
        check("9 boosts give no advancement (" + glideBoosts() + " counted)", glideBoosts() == 9 && !done("frequent_flyer"));
        land();
        check("scene: gliding again", startGlide());
        glideAndBoost();
        check("a new flight counts from 1", glideBoosts() == 1 && !done("frequent_flyer"));
        for (int boost = 2; boost <= 10; boost++) {
            glideAndBoost();
        }
        check("10 boosts in one flight give Frequent Flyer", glideBoosts() == 10 && done("frequent_flyer"));
        land();
        run("advancement revoke @a only celestium:celestium/frequent_flyer", "clear @a");
    }

    private void wearGlideSet(String chest, String legs) {
        run("clear @a", "item replace entity @a armor.chest with " + chest, "item replace entity @a armor.legs with " + legs);
        context.waitTicks(5);
    }

    /** Falls from high up and opens the wings with the jump key, like a player. */
    private boolean startGlide() {
        run("tp @a 0.5 260 0.5 0 10");
        context.waitTicks(8);
        tapJump();
        context.waitTicks(5);
        return context.computeOnClient(client -> client.player.isFallFlying())
                && server.computeOnServer(minecraft -> player(minecraft).isFallFlying());
    }

    /** Ends the cooldown, then boosts once and returns the count of the flight. */
    private int glideAndBoost() {
        setCooldownEnd(0L);
        context.waitTicks(2);
        tapJump();
        context.waitTicks(3);
        return glideBoosts();
    }

    private void land() {
        run("tp @a 0.5 101 0.5 0 0", "fill -2 100 -2 2 100 2 stone");
        context.waitFor(client -> client.player.onGround() && !client.player.isFallFlying());
        context.waitTicks(5);
        setCooldownEnd(0L);
        context.waitTicks(2);
    }

    private void tapJump() {
        context.getInput().holdKeyFor(options -> options.keyJump, 1);
    }

    private Vec3 clientVelocity() {
        return context.computeOnClient(client -> client.player.getDeltaMovement());
    }

    private static Vec3 horizontal(Vec3 velocity) {
        return new Vec3(velocity.x, 0.0D, velocity.z);
    }

    private Object leggingsState() {
        return server.computeOnServer(minecraft -> {
            Map<?, ?> states = (Map<?, ?>) read(CelestiumLeggingsManager.class, null, "STATES");
            return states.get(player(minecraft).getUUID());
        });
    }

    private int glideBoosts() {
        Object state = leggingsState();
        return state == null ? 0 : (int) read(state.getClass(), state, "glideBoostsThisFlight");
    }

    private boolean onCooldown() {
        Object state = leggingsState();
        return state != null && server.computeOnServer(minecraft ->
                (long) read(state.getClass(), state, "cooldownEndsAt") > minecraft.overworld().getGameTime());
    }

    private void setCooldownEnd(long tick) {
        server.runOnServer(minecraft -> {
            Map<?, ?> states = (Map<?, ?>) read(CelestiumLeggingsManager.class, null, "STATES");
            Object state = states.get(player(minecraft).getUUID());
            if (state != null) {
                try {
                    var field = state.getClass().getDeclaredField("cooldownEndsAt");
                    field.setAccessible(true);
                    field.setLong(state, tick);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            }
        });
        context.runOnClient(client -> CelestiumThrustCooldownHud.syncCooldown(0));
    }

    private boolean done(String advancement) {
        return server.computeOnServer(minecraft -> player(minecraft).getAdvancements()
                .getOrStartProgress(minecraft.getAdvancements().get(Identifier.fromNamespaceAndPath("celestium", "celestium/" + advancement))).isDone());
    }

    // ---------- helpers ----------

    private <T> T onServer(BiFunction<ServerPlayer, ServerLevel, T> action) {
        return server.computeOnServer(minecraft -> action.apply(player(minecraft), minecraft.overworld()));
    }

    private static ServerPlayer player(MinecraftServer minecraft) {
        return minecraft.getPlayerList().getPlayers().getFirst();
    }

    private static String fmt(double value) {
        return String.format("%.2f", value);
    }

    private void step(String name, Runnable step) {
        try {
            step.run();
        } catch (Throwable error) {
            error.printStackTrace(System.out);
            check(name + " crashed: " + error, false);
            context.getInput().releaseKey(options -> options.keyJump);
            context.getInput().releaseKey(options -> options.keyAttack);
            context.getInput().releaseKey(options -> options.keyShift);
        }
    }

    private void log(String text) {
        System.out.println("PHASE10 " + text);
    }

    private void check(String name, boolean passed) {
        checks++;
        System.out.println("PHASE10 " + (passed ? "PASS " : "FAIL ") + name);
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
