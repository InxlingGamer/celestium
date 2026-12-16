package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.block.ModBlocks;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.migration.LegacyContentBridge;
import net.inklinggamer.celestium.migration.LegacyMigrationState;
import net.inklinggamer.celestium.network.ToggleCelestiumPickaxeAreaModePayload;
import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.inklinggamer.celestium.player.CelestiumPickaxeManager;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/** Reproduces the release blockers found in the 1.1.2 audit: kick crash, old-world bridge, protected areas, Vision opt-in. */
public final class ReleaseBlockerClientGameTest implements FabricClientGameTest {
    private static final int KICKS_PER_TOOL = 10;
    private static final String OLD = LegacyContentBridge.LEGACY_MOD_ID;
    private static final BlockPos LOOT_CHEST = new BlockPos(400, 100, 400);
    private static final BlockPos OLD_CHEST = new BlockPos(402, 100, 400);
    private static final BlockPos OLD_BLOCK = new BlockPos(404, 100, 400);

    private static volatile boolean denyBreaking;
    private static final AtomicInteger BREAKS_REPORTED = new AtomicInteger();

    private final List<String> failures = new ArrayList<>();

    private interface Step {
        void run() throws Exception;
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !denyBreaking);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> BREAKS_REPORTED.incrementAndGet());
        context.runOnClient(client -> client.options.pauseOnLostFocus = false);

        TestWorldSave save;
        try (var world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            save = world.getWorldSave();
            context.waitTicks(60);
            step("new world", () -> check("a new world does not warn about old content", !warned(server)));
            step("server without Celestium", () -> checkItemsWithoutCelestiumTags(server));
            step("old content", () -> placeOldContent(context, server));
        }
        // Reopening loads every chunk again, the way a player opens a world saved by an older version.
        try (var world = save.open()) {
            TestServerContext server = world.getServer();
            server.runCommand("gamerule spawn_mobs false");
            server.runCommand("gamemode survival @a");
            server.runCommand("effect give @a resistance infinite 4 true");
            server.runCommand("fill -20 79 -20 20 79 20 stone");
            server.runCommand("tp @a 0.5 80 0.5 0 20");
            context.waitTicks(60);

            step("old-world bridge", () -> checkBridge(context, server));
            step("protected areas", () -> checkProtection(context, server));
            step("vision allowed", () -> check("Vision turns on when the server runs Celestium", toggleVision(context, server)));

            server.runCommand("tp @p 3000 120 3000");
            context.waitTicks(3);
        }
        step("queue", () -> check("no old chunks are kept after leaving a world",
                ((Collection<?>) read(LegacyContentBridge.class, null, "PENDING_CHUNKS")).isEmpty()));
        step("vision denied", () -> checkVisionWithoutServerSupport(context));
        // Last, because the original bug takes the whole game down.
        report("before the kick test");
        checkKicks(context);
        report("all release blocker checks");
    }

    /** Joining a server rebuilds every item with the tags of that server. One without Celestium has none of ours, and an error there ends the connection. */
    private void checkItemsWithoutCelestiumTags(TestServerContext server) {
        server.runOnServer(minecraft -> {
            var registries = HolderLookup.Provider.create(minecraft.registryAccess().listRegistries().map(WithoutCelestiumTags::new));
            String problem = "";
            try {
                BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries);
            } catch (RuntimeException error) {
                problem = " (" + error.getMessage() + ")";
            }
            check("a player with Celestium can join a server without it" + problem, problem.isEmpty());
        });
    }

    private record WithoutCelestiumTags<T>(HolderLookup.RegistryLookup<T> parent) implements HolderLookup.RegistryLookup.Delegate<T> {
        @Override
        public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
            return tag.location().getNamespace().equals("celestium") ? Optional.empty() : parent.get(tag);
        }
    }

    private void placeOldContent(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("forceload add 400 400");
        context.waitTicks(40);
        server.runCommand("setblock 400 100 400 chest{LootTable:\"minecraft:chests/simple_dungeon\"}");
        server.runCommand("setblock 402 100 400 chest{Items:[{Slot:0b,id:\"" + OLD + ":celestium_pickaxe\",count:1}]}");
        server.runCommand("setblock 404 100 400 " + OLD + ":celestium_block");
        server.runCommand("summon chest_minecart 406.5 101 400.5 {NoGravity:1b,LootTable:\"minecraft:chests/simple_dungeon\"}");
        context.waitTicks(40);
        waitFor(context, server, "the first visit finishes its queue", minecraft ->
                ((Collection<?>) read(LegacyContentBridge.class, null, "PENDING_CHUNKS")).isEmpty());
        server.runOnServer(minecraft -> check("scene: unopened chest, old item and old block are in place",
                minecraft.overworld().getBlockEntity(LOOT_CHEST) instanceof RandomizableContainer chest && chest.getLootTable() != null
                        && minecraft.overworld().getBlockEntity(OLD_CHEST) instanceof Container old && !old.getItem(0).isEmpty()
                        && !minecraft.overworld().getBlockState(OLD_BLOCK).isAir()));
    }

    private void checkBridge(ClientGameTestContext context, TestServerContext server) {
        waitFor(context, server, "the bridge finishes its queue", minecraft ->
                ((Collection<?>) read(LegacyContentBridge.class, null, "PENDING_CHUNKS")).isEmpty());
        context.waitTicks(40);

        server.runOnServer(minecraft -> {
            ServerLevel level = minecraft.overworld();
            check("an unopened chest keeps its loot table after a chunk reload",
                    level.getBlockEntity(LOOT_CHEST) instanceof RandomizableContainer chest && chest.getLootTable() != null);
            int carts = 0;
            for (var entity : level.getAllEntities()) {
                if (entity instanceof ContainerEntity cart) {
                    carts++;
                    check("an unopened chest minecart keeps its loot table", cart.getContainerLootTable() != null);
                }
            }
            check("the chest minecart scene exists", carts == 1);
            check("an old item in a chest is still converted",
                    level.getBlockEntity(OLD_CHEST) instanceof Container chest && chest.getItem(0).is(ModItems.CELESTIUM_PICKAXE));
            check("an old block is still converted", level.getBlockState(OLD_BLOCK).is(ModBlocks.CELESTIUM_BLOCK));
        });
        check("converting old content logs the backup warning", warned(server));

        server.runCommand("summon warden 0 80 -10 {NoAI:1b}");
        context.waitTicks(10);
        server.runCommand("execute as @p run damage @e[type=warden,limit=1] 100000 player_attack by @p");
        context.waitTicks(40);
        server.runOnServer(minecraft -> {
            check("killing a Warden completes the advancement", done(minecraft, "celestium", "executioner_of_the_deep"));
            check("killing a Warden does not also complete the old copy", !done(minecraft, OLD, "executioner_of_the_deep"));
        });

        server.runCommand("clear @p");
        server.runCommand("advancement grant @p only " + OLD + ":celestium/touch_grass");
        context.waitTicks(40);
        server.runOnServer(minecraft -> {
            check("old advancement progress still transfers", done(minecraft, "celestium", "touch_grass"));
            check("transferred progress gives no second reward", !player(minecraft).getInventory().contains(new ItemStack(Items.HEAVY_CORE)));
        });
        server.runCommand("kill @e[type=item]");
        server.runCommand("forceload remove 400 400");
    }

    private void checkProtection(ClientGameTestContext context, TestServerContext server) {
        // The border ends at x = 4.5. Everything from x = 5 is off limits, the same check spawn protection uses.
        server.runCommand("worldborder center 0 0");
        server.runCommand("worldborder set 9");
        server.runCommand("fill 2 80 3 9 80 3 diamond_ore");
        server.runCommand("fill 3 79 -4 5 79 -2 clay");
        server.runCommand("fill 3 81 -4 5 81 -2 stone");
        server.runCommand("fill 3 79 -1 5 79 1 farmland");
        server.runCommand("fill 3 80 -1 5 80 1 wheat[age=7]");
        server.runCommand("tp @p 2.5 80 1.5");
        context.waitTicks(5);
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            ServerLevel level = minecraft.overworld();
            expect("scene: ores", 8, count(level, 2, 80, 3, 9, 80, 3, Blocks.DIAMOND_ORE));
            expect("scene: clay", 9, count(level, 3, 79, -4, 5, 79, -2, Blocks.CLAY));
            expect("scene: stone", 9, count(level, 3, 81, -4, 5, 81, -2, Blocks.STONE));
            expect("scene: ripe crops", 9, ripe(level, 3, 80, -1, 5, 80, 1));
            check("scene: x = 5 is protected", !level.mayInteract(player, new BlockPos(5, 80, 3)));
            check("scene: x = 4 is allowed", level.mayInteract(player, new BlockPos(4, 80, 3)));

            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_PICKAXE));
            player.gameMode.destroyBlock(new BlockPos(3, 80, 3));
            expect("vein mining leaves protected ores", 5, count(level, 5, 80, 3, 9, 80, 3, Blocks.DIAMOND_ORE));
            expect("vein mining takes the allowed ores", 0, count(level, 2, 80, 3, 4, 80, 3, Blocks.DIAMOND_ORE));

            ItemStack pickaxe = new ItemStack(ModItems.CELESTIUM_PICKAXE);
            CelestiumPickaxeHelper.setAreaMiningEnabled(pickaxe, true);
            player.setItemSlot(EquipmentSlot.MAINHAND, pickaxe);
            CelestiumPickaxeManager.beginMiningSelection(player, new BlockPos(4, 81, -3), Direction.UP);
            player.gameMode.destroyBlock(new BlockPos(4, 81, -3));
            expect("3x3 mining leaves protected stone", 3, count(level, 3, 81, -4, 5, 81, -2, Blocks.STONE));

            ItemStack shovel = new ItemStack(ModItems.CELESTIUM_SHOVEL);
            CelestiumShovelHelper.toggleAreaMining(shovel);
            player.setItemSlot(EquipmentSlot.MAINHAND, shovel);
            CelestiumShovelManager.beginMiningSelection(player, new BlockPos(4, 79, -3), Direction.UP);
            player.gameMode.destroyBlock(new BlockPos(4, 79, -3));
            expect("3x3 digging leaves protected clay", 3, count(level, 3, 79, -4, 5, 79, -2, Blocks.CLAY));

            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_HOE));
            CelestiumHoeManager.harvestAndReplant(level, player, InteractionHand.MAIN_HAND, new BlockPos(4, 80, 0));
            expect("the hoe leaves protected crops", 3, ripe(level, 3, 80, -1, 5, 80, 1));
        });
        server.runCommand("worldborder set 10000");

        server.runCommand("fill -3 79 5 3 79 8 farmland");
        server.runCommand("fill -3 80 5 3 80 8 wheat[age=7]");
        server.runCommand("fill -8 80 5 -8 80 6 coal_ore");
        context.waitTicks(4);
        server.runOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            ServerLevel level = minecraft.overworld();
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_HOE));
            expect("claim scene exists", 28, ripe(level, -3, 80, 5, 3, 80, 8));
            denyBreaking = true;
            try {
                boolean harvested = CelestiumHoeManager.harvestAndReplant(level, player, InteractionHand.MAIN_HAND, new BlockPos(0, 80, 6));
                expect("the hoe takes nothing where a claim denies breaking", 28, ripe(level, -3, 80, 5, 3, 80, 8));
                check("a fully denied harvest reports nothing harvested", !harvested);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_PICKAXE));
                player.gameMode.destroyBlock(new BlockPos(-8, 80, 5));
                expect("the pickaxe takes nothing where a claim denies breaking", 2, count(level, -8, 80, 5, -8, 80, 6, Blocks.COAL_ORE));
            } finally {
                denyBreaking = false;
            }
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_HOE));
            BREAKS_REPORTED.set(0);
            CelestiumHoeManager.harvestAndReplant(level, player, InteractionHand.MAIN_HAND, new BlockPos(0, 80, 6));
            expect("an allowed harvest still takes the 3x3", 19, ripe(level, -3, 80, 5, 3, 80, 8));
            expect("each harvested crop is reported to other mods", 9, BREAKS_REPORTED.get());
        });
        server.runCommand("kill @e[type=item]");
    }

    private void checkVisionWithoutServerSupport(ClientGameTestContext context) {
        Identifier channel = ToggleCelestiumPickaxeAreaModePayload.ID.id();
        @SuppressWarnings("unchecked")
        var handler = (ServerPlayNetworking.PlayPayloadHandler<ToggleCelestiumPickaxeAreaModePayload>)
                (Object) ServerPlayNetworking.unregisterGlobalReceiver(channel);
        check("the Celestium channel was registered", handler != null);
        try (var world = context.worldBuilder().create()) {
            context.waitTicks(40);
            check("Vision stays off when the server does not announce Celestium", !toggleVision(context, world.getServer()));
        } finally {
            ServerPlayNetworking.registerGlobalReceiver(ToggleCelestiumPickaxeAreaModePayload.ID, handler);
        }
    }

    private static boolean toggleVision(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("item replace entity @p armor.head with celestium:celestium_helmet");
        context.waitTicks(20);
        context.runOnClient(client -> KeyMapping.click(InputConstants.getKey("key.keyboard.x")));
        context.waitTicks(5);
        return context.computeOnClient(client -> (boolean) read(CelestiumXrayController.class, null, "xrayEnabledByPlayer"));
    }

    private void checkKicks(ClientGameTestContext context) {
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("server-ip", "127.0.0.1");
        properties.setProperty("server-port", "25598");
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("enforce-secure-profile", "false");
        try (var server = context.worldBuilder().createServer(properties)) {
            for (boolean shovel : new boolean[]{false, true}) {
                for (int attempt = 1; attempt <= KICKS_PER_TOOL; attempt++) {
                    server.connect();
                    context.waitTicks(40);
                    kickWhileMining(context, server, shovel);
                    log("survived kick " + attempt + " of " + KICKS_PER_TOOL + " with the " + (shovel ? "shovel" : "pickaxe"));
                }
            }
        }
    }

    private void kickWhileMining(ClientGameTestContext context, TestServerContext server, boolean shovel) {
        server.runCommand("gamemode survival @a");
        server.runCommand("effect clear @a");
        server.runCommand("fill -6 120 -6 6 120 6 stone");
        server.runCommand("tp @a 0.5 121 -2.5 0 20");
        context.waitTicks(20);
        server.runCommand("fill -2 121 0 2 124 0 " + (shovel ? "clay" : "obsidian"));
        if (shovel) {
            server.runCommand("effect give @a mining_fatigue infinite 2 true");
        }
        server.runOnServer(minecraft -> {
            ItemStack tool = new ItemStack(shovel ? ModItems.CELESTIUM_SHOVEL : ModItems.CELESTIUM_PICKAXE);
            if (shovel) {
                CelestiumShovelHelper.toggleAreaMining(tool);
            } else {
                CelestiumPickaxeHelper.setAreaMiningEnabled(tool, true);
            }
            player(minecraft).setItemSlot(EquipmentSlot.MAINHAND, tool);
        });
        context.waitTicks(20);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitTicks(15);
        int cracks = context.computeOnClient(client -> ((List<?>) read(
                shovel ? CelestiumShovelClient.class : CelestiumPickaxeClient.class, null, "breakingAnimationPositions")).size());
        check("the player is mining a 3x3 area when kicked (" + (shovel ? "shovel" : "pickaxe") + ")", cracks > 0);
        server.runOnServer(minecraft -> player(minecraft).connection.disconnect(Component.literal("kicked")));
        context.waitTicks(20);
        context.getInput().releaseKey(options -> options.keyAttack);
        check("the kick ended the session", context.computeOnClient(client -> client.level == null));
        context.runOnClient(client -> GameVersion.setScreen(client, new TitleScreen()));
        context.waitTicks(5);
    }

    private void waitFor(ClientGameTestContext context, TestServerContext server, String name, Predicate<MinecraftServer> condition) {
        for (int waited = 0; waited < 1200; waited += 10) {
            if (server.computeOnServer(condition::test)) {
                log(name + " after " + waited + " ticks");
                return;
            }
            context.waitTicks(10);
        }
        check(name, false);
    }

    private static boolean warned(TestServerContext server) {
        return server.computeOnServer(minecraft ->
                (boolean) read(LegacyMigrationState.class, LegacyMigrationState.get(minecraft), "warningLogged"));
    }

    private static boolean done(MinecraftServer server, String namespace, String path) {
        var advancement = server.getAdvancements().get(Identifier.fromNamespaceAndPath(namespace, "celestium/" + path));
        return advancement != null && player(server).getAdvancements().getOrStartProgress(advancement).isDone();
    }

    static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    static int count(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) {
            if (level.getBlockState(pos).is(block)) count++;
        }
        return count;
    }

    private static int ripe(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) == 7) count++;
        }
        return count;
    }

    static Object read(Class<?> type, Object instance, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private void step(String name, Step step) {
        try {
            step.run();
        } catch (Throwable error) {
            error.printStackTrace(System.out);
            failures.add(name + " stopped early: " + error);
        }
    }

    private void expect(String name, int expected, int actual) {
        check(name + " (expected " + expected + ", got " + actual + ")", expected == actual);
    }

    private void check(String name, boolean passed) {
        log((passed ? "PASS " : "FAIL ") + name);
        if (!passed) failures.add(name);
    }

    private void report(String stage) {
        log(stage + ": " + failures.size() + " failed");
        if (!failures.isEmpty() && !Boolean.getBoolean("celestium.blockerReproduce")) {
            throw new AssertionError("Release blocker checks failed:\n" + String.join("\n", failures));
        }
    }

    private static void log(String message) {
        System.out.println("BLOCKER " + message);
    }
}
