package net.inklinggamer.celestium.client;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.inklinggamer.celestium.block.ModBlocks;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.entity.WardenBossBarManager;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.migration.LegacyContentBridge;
import net.inklinggamer.celestium.player.CelestiumBootsManager;
import net.inklinggamer.celestium.player.CelestiumExperienceManager;
import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.inklinggamer.celestium.player.CelestiumPickaxeManager;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.player.CelestiumSpearManager;
import net.inklinggamer.celestium.player.CelestiumSwordManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.server.RunningOnDifferentThreadException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.count;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.player;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/** Reproduces the gameplay bugs found in the 1.1.2 audit: tools, flight, armor, spear, Warden, HUD and text. */
public final class GameplayFixesClientGameTest implements FabricClientGameTest {
    private static final int VEIN_LIMIT = 128;
    private static final List<Class<?>> STATEFUL_CLASSES = List.of(
            CelestiumBootsManager.class, CelestiumExperienceManager.class, CelestiumHoeManager.class,
            CelestiumLeggingsManager.class, CelestiumPickaxeManager.class, CelestiumShovelManager.class,
            CelestiumSpearManager.class, CelestiumSwordManager.class, WardenBossBarManager.class);

    private static volatile boolean denyBreaking;

    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private UUID stunnedPig;

    private interface Step {
        void run() throws Exception;
    }

    private interface PlayerAction {
        void run(ServerPlayer player, ServerLevel level);
    }

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !denyBreaking);
        context.runOnClient(client -> client.options.pauseOnLostFocus = false);

        TestWorldSave save;
        try (var world = context.worldBuilder().create()) {
            server = world.getServer();
            save = world.getWorldSave();
            run("gamerule spawn_mobs false", "gamerule natural_health_regeneration false", "gamerule keep_inventory true",
                    "gamerule immediate_respawn true", "gamemode survival @a", "tp @a 0.5 80 0.5 0 20");
            context.waitTicks(40);
            run("fill -20 79 -20 20 79 20 stone", "tp @a 0.5 80 0.5 0 20");
            context.waitTicks(20);

            step("tools that break", this::checkToolBreaking);
            step("vein limit", this::checkVeinLimit);
            step("block tier", this::checkBlockTier);
            step("denied breaks", this::checkDeniedBreaks);
            step("usable blocks", this::checkUsableBlocks);
            step("double jump", this::checkDoubleJump);
            step("ground slam", this::checkGroundSlam);
            step("symbiote", this::checkSymbiote);
            step("flight", this::checkFlight);
            step("melee effects", this::checkMeleeEffects);
            step("armor swap", this::checkArmorSwap);
            step("item name", this::checkItemNamePosition);
            step("offhand hoe", this::checkOffhandHoe);
            step("Warden bar", this::checkWardenBar);
            step("text", this::checkText);
            step("before leaving", this::fillStateBeforeLeaving);
        }
        step("static state", () -> check("no player, mob or Warden data is left after leaving a world: " + leftovers(), leftovers().isEmpty()));
        try (var world = save.open()) {
            server = world.getServer();
            step("reopened world", this::checkReopenedWorld);
        }

        log("all gameplay checks: " + failures.size() + " failed");
        if (!failures.isEmpty()) {
            throw new AssertionError("Gameplay checks failed:\n" + String.join("\n", failures));
        }
    }

    private void checkToolBreaking() {
        run("fill 1 80 3 5 80 3 diamond_ore", "fill -6 79 2 -4 79 4 clay");
        context.waitTicks(2);
        onServer((player, level) -> {
            expect("scene: ores", 5, count(level, 1, 80, 3, 5, 80, 3, Blocks.DIAMOND_ORE));
            // [1.3] Break protection: the tools no longer break, they go dormant at one point left, and the rest stops there too.
            player.setItemSlot(EquipmentSlot.MAINHAND, usesLeft(ModItems.CELESTIUM_PICKAXE, 1));
            player.gameMode.destroyBlock(new BlockPos(1, 80, 3));
            check("scene: the pickaxe went dormant", CelestiumGear.isDormant(player.getMainHandItem()));
            expect("ores stay in the world after the pickaxe goes dormant", 4, count(level, 1, 80, 3, 5, 80, 3, Blocks.DIAMOND_ORE));
            expect("the last ore dropped its diamond", 1, dropped(level, Items.DIAMOND));

            ItemStack shovel = usesLeft(ModItems.CELESTIUM_SHOVEL, 1);
            CelestiumShovelHelper.toggleAreaMining(shovel);
            player.setItemSlot(EquipmentSlot.MAINHAND, shovel);
            CelestiumShovelManager.beginMiningSelection(player, new BlockPos(-5, 79, 3), Direction.UP);
            // The center goes first, so give it one more use: the shovel must go dormant on an extra block.
            shovel.setDamageValue(shovel.getMaxDamage() - 3);
            player.gameMode.destroyBlock(new BlockPos(-5, 79, 3));
            check("scene: the shovel went dormant", CelestiumGear.isDormant(player.getMainHandItem()));
            expect("clay stays in the world after the shovel goes dormant", 7, count(level, -6, 79, 2, -4, 79, 4, Blocks.CLAY));
        });
        run("kill @e[type=item]", "fill 1 80 3 5 80 3 air", "fill -6 79 2 -4 79 4 stone");
    }

    private void checkVeinLimit() {
        for (boolean area : new boolean[]{false, true}) {
            run("fill -15 90 -15 15 94 4 iron_ore", "tp @p 0.5 95 0.5");
            context.waitTicks(10);
            onServer((player, level) -> {
                int before = count(level, -15, 90, -15, 15, 94, 4, Blocks.IRON_ORE);
                expect("scene: big vein", 3100, before);
                ItemStack pickaxe = new ItemStack(ModItems.CELESTIUM_PICKAXE);
                CelestiumPickaxeHelper.setAreaMiningEnabled(pickaxe, area);
                player.setItemSlot(EquipmentSlot.MAINHAND, pickaxe);
                CelestiumPickaxeManager.beginMiningSelection(player, new BlockPos(0, 94, 0), Direction.UP);
                long start = System.nanoTime();
                player.gameMode.destroyBlock(new BlockPos(0, 94, 0));
                long millis = (System.nanoTime() - start) / 1_000_000;
                int mined = before - count(level, -15, 90, -15, 15, 94, 4, Blocks.IRON_ORE);
                expect("one click on a 3,100-ore vein stops at the limit, 3x3 mode " + area + ", took " + millis + " ms", VEIN_LIMIT, mined);
            });
            run("kill @e[type=item]", "kill @e[type=experience_orb]");
        }
        run("fill -15 90 -15 15 94 4 air", "fill 2 80 2 4 82 4 coal_ore", "tp @p 0.5 80 0.5");
        context.waitTicks(10);
        onServer((player, level) -> {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_PICKAXE));
            player.gameMode.destroyBlock(new BlockPos(2, 81, 2));
            expect("an ordinary 27-ore vein is still mined whole", 0, count(level, 2, 80, 2, 4, 82, 4, Blocks.COAL_ORE));
        });
        run("kill @e[type=item]", "kill @e[type=experience_orb]");
    }

    private void checkBlockTier() {
        onServer((player, level) -> {
            BlockPos pos = new BlockPos(2, 80, 2);
            for (Item pickaxe : List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.GOLDEN_PICKAXE, Items.IRON_PICKAXE,
                    Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE, ModItems.CELESTIUM_PICKAXE)) {
                level.setBlockAndUpdate(pos, ModBlocks.CELESTIUM_BLOCK.defaultBlockState());
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(pickaxe));
                player.gameMode.destroyBlock(pos);
                check("scene: the block was broken", level.getBlockState(pos).isAir());
                boolean collects = pickaxe == Items.NETHERITE_PICKAXE || pickaxe == ModItems.CELESTIUM_PICKAXE;
                expect("Block of Celestium dropped for " + BuiltInRegistries.ITEM.getKey(pickaxe).getPath(),
                        collects ? 1 : 0, dropped(level, ModBlocks.CELESTIUM_BLOCK.asItem()));
            }
        });
    }

    private void checkDeniedBreaks() {
        onServer((player, level) -> {
            BlockPos pos = new BlockPos(2, 80, 2);
            level.setBlockAndUpdate(pos, Blocks.COAL_ORE.defaultBlockState());
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_PICKAXE));
            denyBreaking = true;
            try {
                for (int attempt = 0; attempt < 100; attempt++) {
                    player.gameMode.destroyBlock(pos);
                }
            } finally {
                denyBreaking = false;
            }
            check("scene: every break was denied", level.getBlockState(pos).is(Blocks.COAL_ORE));
            int records = 0;
            for (Field field : player.gameMode.getClass().getDeclaredFields()) {
                if (Collection.class.isAssignableFrom(field.getType())) {
                    records += ((Collection<?>) read(player.gameMode.getClass(), player.gameMode, field.getName())).size();
                }
            }
            expect("records kept after 100 denied breaks", 0, records);
            level.removeBlock(pos, false);
        });
    }

    /** Right-click toggles 3x3 mode, but not on blocks that the click itself uses. */
    private void checkUsableBlocks() {
        BlockPos pos = new BlockPos(2, 80, 2);
        BlockHitResult click = new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false);
        for (String block : List.of("stone", "oak_door", "oak_trapdoor", "oak_fence_gate", "note_block", "red_bed", "bell", "cake", "oak_button", "lever", "anvil", "chest")) {
            run("setblock 2 80 2 air", "setblock 2 80 2 " + block);
            onServer((player, level) -> {
                check("scene: " + block + " is placed", !level.getBlockState(pos).isAir());
                player.snapTo(0.5D, 80.0D, 2.5D);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_PICKAXE));
                boolean pickaxe = CelestiumPickaxeHelper.canToggleAreaMining(player, level, click, GameType.SURVIVAL);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SHOVEL));
                boolean shovel = CelestiumShovelHelper.canToggleAreaMining(player, level, click, GameType.SURVIVAL);
                boolean toggles = block.equals("stone");
                check("right-clicking " + block + (toggles ? " toggles 3x3 mode" : " uses the block") + " (pickaxe " + pickaxe + ", shovel " + shovel + ")",
                        pickaxe == toggles && shovel == toggles);
            });
        }
        run("setblock 2 80 2 air", "kill @e[type=item]");
    }

    private void checkDoubleJump() throws InterruptedException {
        equip("legs", "celestium:celestium_leggings");
        run("tp @p 0.5 80 0.5 0 0");
        context.waitTicks(20);
        double ground = context.computeOnClient(client -> client.player.getY());
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.waitTicks(3);
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        double top = ground;
        for (int tick = 0; tick < 30; tick++) {
            context.waitTick();
            top = Math.max(top, context.computeOnClient(client -> client.player.getY()));
        }
        log(String.format(Locale.ROOT, "double jump peak: %.3f blocks", top - ground));
        check("pressing jump twice still launches the player", top - ground > 2.0D);
        check("the jump starts its cooldown", cooldownActive());

        // Packets arrive on the network thread. Vanilla hands them to the server thread before touching the player.
        context.waitTicks(80);
        run("tp @p 0.5 150 0.5");
        context.waitTicks(5);
        ServerPlayer player = server.computeOnServer(minecraft -> player(minecraft));
        Throwable[] outcome = new Throwable[1];
        Thread network = new Thread(() -> player.connection.handlePlayerAbilities(flyPacket()), "Test network thread");
        network.setUncaughtExceptionHandler((thread, error) -> outcome[0] = error);
        network.start();
        network.join();
        check("the double jump is not handled on the network thread: " + outcome[0], outcome[0] instanceof RunningOnDifferentThreadException);
        context.waitTicks(3);
        check("the double jump is handled on the server thread afterwards", cooldownActive());
        run("tp @p 0.5 80 0.5");
        context.waitTicks(70);
    }

    private void checkGroundSlam() {
        run("fill -2 79 -2 2 79 2 dirt", "tp @p 0.5 80 0.5 0 90");
        equip("weapon", "celestium:celestium_shovel");
        context.waitTicks(10);
        expect("the first slam is ready at once", 0, slamCooldown());
        slam();
        onServer((player, level) -> expect("holding the button past the landing does not dig the ground away", 25, count(level, -2, 79, -2, 2, 79, 2, Blocks.DIRT)));
        int afterSlam = slamCooldown();
        check("a slam starts the cooldown (" + afterSlam + " ticks left)", afterSlam > 540 && afterSlam < 600);

        equip("weapon", "air");
        equip("weapon", "celestium:celestium_shovel");
        check("another shovel has the same cooldown", slamCooldown() > 500);
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.empty()));
        int before = slamCooldown();
        slam();
        int after = slamCooldown();
        String message = context.computeOnClient(client -> ((Component) read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "overlayMessageString")).getString());
        check("a slam that is too early does not start (" + before + ", then " + after + " ticks left)", after > 0 && after < before);
        int shown = message.matches(".*Ground Slam.* \\S*\\d+ s") ? Integer.parseInt(message.replaceAll("§.", "").replaceAll("\\D", "")) : -1;
        check("it shows the seconds left: " + message, shown * 20 >= after && shown * 20 < before + 20);
        onServer((player, level) -> expect("a slam that is too early does not dig", 25, count(level, -2, 79, -2, 2, 79, 2, Blocks.DIRT)));

        run("kill @p");
        context.waitTicks(20);
        check("the cooldown is kept after dying", slamCooldown() > 0);
        run("tp @p 0.5 80 0.5 0 90");
        setLastSlam(600);
        context.waitTicks(10);
        expect("the cooldown ends", 0, slamCooldown());
        slam();
        check("then the slam works again", slamCooldown() > 540);

        context.getInput().holdKeyFor(options -> options.keyAttack, 20);
        context.waitTicks(5);
        onServer((player, level) -> check("digging works again after the slam", count(level, -2, 79, -2, 2, 79, 2, Blocks.DIRT) < 25));
        run("fill -2 79 -2 2 79 2 stone", "tp @p 0.5 80 0.5 0 0", "kill @e[type=item]");
        equip("weapon", "air");
        context.waitTicks(5);
    }

    /** Jumps, sneaks, attacks, and keeps holding the button for half a second after landing. */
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

    private int slamCooldown() {
        return server.computeOnServer(minecraft -> CelestiumShovelManager.getSlamCooldown(player(minecraft)));
    }

    @SuppressWarnings("unchecked")
    private void setLastSlam(long ticksAgo) {
        onServer((player, level) -> player.setAttached((AttachmentType<Long>) read(CelestiumShovelManager.class, null, "LAST_SLAM"), level.getGameTime() - ticksAgo));
    }

    /** The Sculk Symbiote works in the hotbar and the offhand, and sleeps in the rest of the inventory. */
    private void checkSymbiote() {
        for (String slot : List.of("hotbar.0", "hotbar.8", "weapon.offhand", "inventory.0", "inventory.26")) {
            boolean awake = !slot.startsWith("inventory");
            for (int xp : new int[] {100, 0}) {
                run("effect clear @p", "xp set @p 0 levels", "xp set @p 0 points");
                onServer((player, level) -> {
                    player.setHealth(player.getMaxHealth());
                    player.totalExperience = 0;
                    player.giveExperiencePoints(xp);
                });
                run("item replace entity @p " + slot + " with celestium:skulk_venom");
                context.waitTicks(50);
                onServer((player, level) -> {
                    String scene = "the symbiote in " + slot + " with " + xp + " XP ";
                    check("scene: " + scene + "is there", player.getInventory().contains(new ItemStack(ModItems.SKULK_VENOM)));
                    boolean buffs = player.hasEffect(MobEffects.STRENGTH) && player.hasEffect(MobEffects.HASTE) && player.hasEffect(MobEffects.SPEED);
                    boolean anyBuff = player.hasEffect(MobEffects.STRENGTH) || player.hasEffect(MobEffects.HASTE) || player.hasEffect(MobEffects.SPEED);
                    boolean wither = player.hasEffect(MobEffects.WITHER);
                    int paid = xp - player.totalExperience;
                    if (awake && xp > 0) {
                        check(scene + "gives its buffs and takes XP (" + paid + ")", buffs && !wither && paid >= 4 && paid <= 6);
                    } else if (awake) {
                        check(scene + "gives Wither", wither && !anyBuff);
                    } else {
                        check(scene + "sleeps (" + paid + " XP taken)", !anyBuff && !wither && paid == 0);
                    }
                });
                run("item replace entity @p " + slot + " with air");
            }
        }
        run("effect clear @p");
        onServer((player, level) -> player.setHealth(player.getMaxHealth()));
    }

    private void checkFlight() {
        equip("legs", "air");
        setMayFly(true);
        equip("legs", "celestium:celestium_leggings");
        check("another mod's flight still works while wearing the leggings", mayFly());
        equip("legs", "air");
        check("another mod's flight survives a leggings swap", mayFly());
        setMayFly(false);

        equip("legs", "celestium:celestium_leggings");
        check("the leggings provide the double jump", doubleJumpReady());
        run("gamemode creative @p");
        context.waitTicks(5);
        check("Creative can fly with the leggings", mayFly());
        equip("legs", "air");
        check("Creative can fly after taking the leggings off", mayFly());
        equip("legs", "celestium:celestium_leggings");
        run("gamemode spectator @p");
        context.waitTicks(5);
        check("Spectator can fly with the leggings", mayFly());
        run("gamemode survival @p", "tp @p 0.5 80 0.5");
        context.waitTicks(5);
        check("the double jump is back after Creative and Spectator", doubleJumpReady());
        run("gamemode adventure @p");
        context.waitTicks(5);
        check("the double jump still works in Adventure", doubleJumpReady());
        run("gamemode survival @p");
        context.waitTicks(5);
        check("the double jump is back in Survival", doubleJumpReady());
        run("kill @p");
        context.waitTicks(40);
        run("tp @p 0.5 80 0.5");
        context.waitTicks(10);
        check("the double jump works after a respawn", doubleJumpReady());
        equip("legs", "air");
        check("taking the leggings off leaves no flight behind", !mayFly());

        equip("legs", "celestium:celestium_leggings");
        run("tp @p 0.5 150 0.5");
        context.waitTicks(5);
        check("scene: first double jump", jumpOnServer());
        equip("legs", "air");
        equip("legs", "celestium:celestium_leggings");
        check("swapping the leggings does not reset the cooldown", !jumpOnServer());
        run("tp @p 0.5 80 0.5");
        context.waitTicks(80);
        run("tp @p 0.5 150 0.5");
        context.waitTicks(5);
        check("the double jump works again after the cooldown", jumpOnServer());
        run("tp @p 0.5 80 0.5");
        context.waitTicks(70);
        equip("legs", "air");
    }

    private void checkMeleeEffects() {
        onServer((player, level) -> {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CELESTIUM_SPEAR));
            Mob shot = spawn(level, GameVersion.COW, 3);
            check("scene: the arrow hit", shot.hurtServer(level, level.damageSources().arrow(arrow(level, player), player), 1.0F));
            check("an arrow does not apply the spear's Wither", !shot.hasEffect(MobEffects.WITHER));
            check("an arrow does not stun", !CelestiumSpearManager.isStunned(shot));
            ((Map<?, ?>) read(CelestiumSpearManager.class, null, "STATES")).clear();
            Mob pricked = spawn(level, GameVersion.COW, 4);
            check("scene: Thorns hit", pricked.hurtServer(level, level.damageSources().thorns(player), 1.0F));
            check("Thorns damage does not stun", !CelestiumSpearManager.isStunned(pricked));
            ((Map<?, ?>) read(CelestiumSpearManager.class, null, "STATES")).clear();
            Mob stabbed = spawn(level, GameVersion.COW, 5);
            player.attack(stabbed);
            check("a spear hit still applies Wither", stabbed.hasEffect(MobEffects.WITHER));
            check("a spear hit still stuns", CelestiumSpearManager.isStunned(stabbed));

            Mob warden = spawn(level, GameVersion.WARDEN, 6);
            warden.setNoAi(true);
            ItemStack mace = new ItemStack(Items.MACE);
            player.setItemSlot(EquipmentSlot.MAINHAND, mace);
            check("scene: the arrow hit the Warden", warden.hurtServer(level, level.damageSources().arrow(arrow(level, player), player), 5.0F));
            expect("an arrow does not wear down the mace", 0, mace.getDamageValue());
            makeVulnerable(warden);
            player.attack(warden);
            check("a mace hit on the Warden still costs extra durability (" + mace.getDamageValue() + ")", mace.getDamageValue() > 1);

            player.setGameMode(GameType.CREATIVE);
            player.setItemSlot(EquipmentSlot.MAINHAND, almostBroken(Items.MACE));
            makeVulnerable(warden);
            float health = warden.getHealth();
            player.attack(warden);
            check("scene: the Creative hit landed", warden.getHealth() < health);
            check("a Creative mace survives hitting the Warden", player.getMainHandItem().is(Items.MACE));
            player.setGameMode(GameType.SURVIVAL);
            List.of(shot, pricked, stabbed, warden).forEach(Entity::discard);
        });
        context.waitTicks(5);
    }

    private void checkArmorSwap() {
        equip("chest", "air");
        onServer((player, level) -> player.setHealth(20.0F));
        equip("chest", "celestium:celestium_chestplate");
        onServer((player, level) -> expect("the chestplate adds 5 hearts", 30, (int) player.getMaxHealth()));
        check("putting the chestplate on does not heal (" + health() + ")", health() <= 20.0F);
        onServer((player, level) -> player.setHealth(21.0F));
        equip("chest", "air");
        equip("chest", "celestium:celestium_chestplate");
        check("swapping the chestplate does not heal (" + health() + ")", health() <= 21.0F);

        onServer((player, level) -> {
            AbstractHorse horse = spawn(level, GameVersion.HORSE, 8);
            horse.setNoAi(true);
            horse.setTamed(true);
            horse.setPersistenceRequired();
            horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
            horse.setHealth(20.0F);
            horse.setItemSlot(EquipmentSlot.BODY, new ItemStack(ModItems.CELESTIUM_HORSE_ARMOR));
        });
        context.waitTicks(5);
        onServer((player, level) -> {
            AbstractHorse horse = horse(level);
            expect("the horse armor doubles health", 40, (int) horse.getMaxHealth());
            // Horses heal a little on their own, at random.
            check("putting the horse armor on does not heal (" + horse.getHealth() + ")", horse.getHealth() <= 22.0F);
        });
    }

    private void checkItemNamePosition() {
        run("effect clear @p", "gamemode survival @p");
        equip("chest", "minecraft:netherite_chestplate");
        checkName("one heart row", true);
        equip("chest", "celestium:celestium_chestplate");
        checkName("two heart rows", true);
        run("effect give @p absorption 60 4 true");
        checkName("three heart rows", true);
        run("effect clear @p", "gamemode creative @p");
        checkName("Creative", false);
        run("gamemode survival @p");
    }

    private void checkName(String scene, boolean hasBars) {
        equip("weapon", "air");
        equip("weapon", "celestium:celestium_sword");
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.literal("Overlay message")));
        context.waitTicks(2);
        context.takeScreenshot("item-name-" + scene.replace(' ', '-').toLowerCase(Locale.ROOT));
        context.runOnClient(client -> {
            GuiRenderState state = new GuiRenderState();
            GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(client, state, 0, 0);
            GameVersion.extractHud(client, graphics);
            ScreenRectangle name = text(state, client.player.getMainHandItem().getHoverName().getString());
            ScreenRectangle overlay = text(state, "Overlay message");
            check("scene: the name and overlay message are shown, " + scene, name != null && overlay != null);
            int barLeft = graphics.guiWidth() / 2 - 91;
            int[] barTop = {graphics.guiHeight()};
            state.forEachElement(element -> {
                ScreenRectangle bounds = element.bounds();
                if (bounds != null && bounds.left() == barLeft && bounds.width() == 9 && bounds.height() == 9) {
                    barTop[0] = Math.min(barTop[0], bounds.top());
                }
            }, GuiRenderState.TraverseRange.ALL);
            log(scene + ": name " + name.top() + "-" + name.bottom() + ", bars start at " + barTop[0]
                    + ", overlay " + overlay.top() + "-" + overlay.bottom() + ", height " + graphics.guiHeight());
            if (hasBars) {
                check("scene: the bars are drawn, " + scene, barTop[0] < graphics.guiHeight());
                check("the item name stays above the bars, " + scene, name.bottom() <= barTop[0] + 1);
            } else {
                expect("the item name does not move, " + scene, graphics.guiHeight() - 45, name.top());
            }
            check("the overlay message stays above the item name, " + scene, overlay.bottom() <= name.top() + 1);
        });
    }

    private static ScreenRectangle text(GuiRenderState state, String content) {
        ScreenRectangle[] found = new ScreenRectangle[1];
        state.forEachText(text -> {
            StringBuilder drawn = new StringBuilder();
            ((FormattedCharSequence) read(text.getClass(), text, "text")).accept((index, style, codePoint) -> {
                drawn.appendCodePoint(codePoint);
                return true;
            });
            if (drawn.toString().equals(content)) {
                text.ensurePrepared();
                found[0] = text.bounds();
            }
        });
        return found[0];
    }

    private void checkOffhandHoe() {
        run("setblock 2 79 2 farmland", "setblock 2 80 2 wheat[age=7]");
        equip("weapon", "celestium:celestium_sword");
        onServer((player, level) -> {
            double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
            ItemStack hoe = usesLeft(ModItems.CELESTIUM_HOE, 1);
            player.setItemSlot(EquipmentSlot.OFFHAND, hoe);
            BlockPos crop = new BlockPos(2, 80, 2);
            player.gameMode.useItemOn(player, level, hoe, InteractionHand.OFF_HAND,
                    new BlockHitResult(Vec3.atCenterOf(crop), Direction.UP, crop, false));
            check("scene: the offhand hoe went dormant", CelestiumGear.isDormant(player.getOffhandItem()));
            expect("the sword keeps its damage when an offhand hoe goes dormant", (int) before, (int) player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        });
        run("kill @e[type=item]", "setblock 2 80 2 air", "setblock 2 79 2 stone");
    }

    private void checkWardenBar() {
        // Dying, respawning inside the 100-block range and then leaving: the bar must follow the new player entity.
        run("forceload add 108 -4 164 4", "spawnpoint @p 110 80 0");
        context.waitTicks(40);
        run("fill 106 79 -4 164 79 4 stone", "tp @p 160.5 80 0.5", "summon warden 163 80 0 {NoAI:1b,PersistenceRequired:1b}");
        context.waitTicks(20);
        expect("scene: the Warden bar is shown", 1, bossBars());
        run("kill @p");
        context.waitTicks(30);
        check("scene: respawned within range", server.computeOnServer(minecraft ->
                player(minecraft).isAlive() && Math.abs(player(minecraft).getX() - 110) < 5));
        expect("the Warden bar is still shown after respawning within range", 1, bossBars());
        run("tp @p 0.5 80 0.5 0 20");
        context.waitTicks(20);
        check("scene: the Warden is still alive", server.computeOnServer(minecraft -> countMobs(minecraft.overworld(), GameVersion.WARDEN) == 1));
        expect("the Warden bar disappears after leaving its range", 0, bossBars());
        run("kill @e[type=warden]", "forceload remove 108 -4 164 4", "spawnpoint @p 0 80 0");
        context.waitTicks(20);
    }

    private void checkText() {
        context.runOnClient(client -> {
            for (Item item : BuiltInRegistries.ITEM) {
                if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("celestium")) {
                    continue;
                }
                List<Component> lines = new ItemStack(item).getTooltipLines(Item.TooltipContext.of(client.level), client.player, TooltipFlag.NORMAL);
                for (Component line : lines.subList(1, lines.size())) {
                    check("translatable tooltip on " + item + ": " + line.getString(),
                            !(line.getContents() instanceof PlainTextContents text) || text.text().isBlank());
                }
            }
            String symbiote = new ItemStack(ModItems.SKULK_VENOM).getHoverName().getString();
            check("the symbiote is spelled like Minecraft's Sculk: " + symbiote, symbiote.equals("Sculk Symbiote"));
        });

        equip("legs", "celestium:celestium_leggings");
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(5);
        check("the 3x3 button has its tooltip", hasTooltip("button.celestium.celestium_portable_crafting"));
        context.clickScreenButton("button.celestium.celestium_portable_crafting");
        context.waitForScreen(CraftingScreen.class);
        check("the Back button has its tooltip", hasTooltip("button.celestium.celestium_return_to_inventory"));
        context.clickScreenButton("button.celestium.celestium_return_to_inventory");
        context.waitForScreen(InventoryScreen.class);
        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    private boolean hasTooltip(String buttonKey) {
        return context.computeOnClient(client -> {
            Screen screen = GameVersion.screen(client);
            AbstractWidget button = screen.children().stream()
                    .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                    .filter(widget -> widget.getMessage().equals(Component.translatable(buttonKey)))
                    .findFirst().orElseThrow();
            Object holder = read(AbstractWidget.class, button, "tooltip");
            return read(holder.getClass(), holder, "tooltip") != null;
        });
    }

    private void fillStateBeforeLeaving() {
        equip("chest", "celestium:celestium_chestplate");
        equip("legs", "celestium:celestium_leggings");
        equip("feet", "celestium:celestium_boots");
        equip("weapon", "celestium:celestium_pickaxe");
        equip("weapon.offhand", "celestium:celestium_hoe");
        run("summon warden 5 80 -5 {NoAI:1b,PersistenceRequired:1b}");
        context.waitTicks(20);
        onServer((player, level) -> {
            player.setHealth(27.0F);
            horse(level).setHealth(35.0F);
            CelestiumPickaxeManager.beginMiningSelection(player, new BlockPos(1, 79, 1), Direction.UP);
            CelestiumExperienceManager.applyHeldXpBonus(player, 1);
            Mob pig = spawn(level, GameVersion.PIG, 3);
            pig.setPersistenceRequired();
            stunnedPig = pig.getUUID();
            stuns().put(stunnedPig, level.getServer().getTickCount() + 100);
        });
        setLastSlam(100);
        context.waitTicks(5);
        context.runOnClient(client -> {
            Mob pig = null;
            for (Entity entity : client.level.entitiesForRendering()) {
                if (entity.getUUID().equals(stunnedPig)) pig = (Mob) entity;
            }
            check("scene: the client sees the pig", pig != null);
            CelestiumSpearManager.isStunned(pig);
        });
        check("the client world does not end a stun early", server.computeOnServer(minecraft -> stuns().containsKey(stunnedPig)));
        server.runOnServer(minecraft -> {
            stuns().put(stunnedPig, minecraft.getTickCount() + 100);
            log("leaving at server tick " + minecraft.getTickCount() + " with " + leftovers());
        });
    }

    private void checkReopenedWorld() {
        int cooldown = slamCooldown();
        check("the slam cooldown is kept after rejoining (" + cooldown + " ticks left)", cooldown > 300 && cooldown < 500);
        context.waitTicks(150);
        onServer((player, level) -> {
            Entity pig = level.getEntity(stunnedPig);
            check("scene: the pig is still there", pig != null);
            check("a stun from the last visit is over after 7 seconds", !CelestiumSpearManager.isStunned((Mob) pig));
            expect("health with the chestplate is kept after rejoining", 27, Math.round(player.getHealth()));
            // Horses heal a little on their own.
            float horseHealth = horse(level).getHealth();
            check("horse health with the armor is kept after reloading (" + horseHealth + ")", horseHealth >= 35.0F && horseHealth < 39.0F);
        });
        check("the double jump works after rejoining", doubleJumpReady());
        equip("legs", "air");
        check("rejoining with the leggings leaves no flight behind", !mayFly());
        equip("chest", "air");
        expect("the extra hearts go away with the chestplate", 20, Math.round(health()));
        onServer((player, level) -> horse(level).setItemSlot(EquipmentSlot.BODY, ItemStack.EMPTY));
        context.waitTicks(5);
        onServer((player, level) -> expect("the extra horse health goes away with the armor", 20, (int) horse(level).getMaxHealth()));
    }

    /** Every collection that managers keep in static fields, except the ones that are constant by design. */
    private static List<String> leftovers() {
        List<String> found = new ArrayList<>();
        for (Class<?> type : STATEFUL_CLASSES) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Object value = read(type, null, field.getName());
                int size = value instanceof Map<?, ?> map ? map.size() : value instanceof Collection<?> collection ? collection.size() : 0;
                if (size > 0) {
                    found.add(type.getSimpleName() + "." + field.getName() + "=" + size);
                }
            }
        }
        int pending = ((Collection<?>) read(LegacyContentBridge.class, null, "PENDING_CHUNKS")).size();
        if (pending > 0) {
            found.add("LegacyContentBridge.PENDING_CHUNKS=" + pending);
        }
        return found;
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Integer> stuns() {
        return (Map<UUID, Integer>) read(CelestiumSpearManager.class, null, "STUNNED_MOBS");
    }

    private boolean cooldownActive() {
        return server.computeOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            Object state = ((Map<?, ?>) read(CelestiumLeggingsManager.class, null, "STATES")).get(player.getUUID());
            return state != null && (long) read(state.getClass(), state, "cooldownEndsAt") > player.level().getGameTime();
        });
    }

    private boolean doubleJumpReady() {
        return server.computeOnServer(minecraft -> CelestiumLeggingsManager.hasActiveFlightPermission(player(minecraft)));
    }

    private boolean mayFly() {
        return server.computeOnServer(minecraft -> player(minecraft).getAbilities().mayfly);
    }

    private void setMayFly(boolean allowed) {
        onServer((player, level) -> {
            player.getAbilities().mayfly = allowed;
            player.onUpdateAbilities();
        });
    }

    private boolean jumpOnServer() {
        return server.computeOnServer(minecraft -> {
            ServerPlayer player = player(minecraft);
            player.setDeltaMovement(Vec3.ZERO);
            CelestiumLeggingsManager.handleFlightToggle(player, flyPacket());
            return player.getDeltaMovement().y > 0.5D;
        });
    }

    private static ServerboundPlayerAbilitiesPacket flyPacket() {
        Abilities abilities = new Abilities();
        abilities.flying = true;
        return new ServerboundPlayerAbilitiesPacket(abilities);
    }

    private float health() {
        return server.computeOnServer(minecraft -> player(minecraft).getHealth());
    }

    private int bossBars() {
        return context.computeOnClient(client -> {
            Object overlay = read(GameVersion.hud(client).getClass(), GameVersion.hud(client), "bossOverlay");
            return ((Map<?, ?>) read(overlay.getClass(), overlay, "events")).size();
        });
    }

    private static Arrow arrow(ServerLevel level, LivingEntity shooter) {
        return new Arrow(level, shooter, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
    }

    /** [1.3] Celestium tools stop one point before breaking: this many uses until they are dormant. */
    private static ItemStack usesLeft(Item item, int uses) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - 1 - uses);
        return stack;
    }

    private static ItemStack almostBroken(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - 1);
        return stack;
    }

    private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, int x) {
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(x + 0.5D, 80.0D, 4.5D);
        level.addFreshEntity(mob);
        return mob;
    }

    private static void makeVulnerable(Entity entity) {
        try {
            Field time;
            try {
                time = LivingEntity.class.getDeclaredField("damageCooldownTime");
            } catch (NoSuchFieldException beforeMinecraft263) {
                time = Entity.class.getDeclaredField("invulnerableTime");
            }
            time.setAccessible(true);
            time.setInt(entity, 0);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static AbstractHorse horse(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof AbstractHorse horse) return horse;
        }
        throw new AssertionError("the horse is missing");
    }

    private static int countMobs(ServerLevel level, EntityType<?> type) {
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity.getType() == type) count++;
        }
        return count;
    }

    /** Counts and removes dropped items of one type. */
    private static int dropped(ServerLevel level, Item item) {
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ItemEntity drop && drop.isAlive() && drop.getItem().is(item)) {
                count += drop.getItem().getCount();
                drop.discard();
            }
        }
        return count;
    }

    private void equip(String slot, String item) {
        run("item replace entity @p " + (slot.equals("weapon") ? "weapon.mainhand" : slot.startsWith("weapon") ? slot : "armor." + slot) + " with " + item);
        context.waitTicks(5);
    }

    private void run(String... commands) {
        for (String command : commands) {
            server.runCommand(command);
        }
    }

    private void onServer(PlayerAction action) {
        server.runOnServer(minecraft -> action.run(player(minecraft), minecraft.overworld()));
    }

    private void step(String name, Step step) {
        try {
            step.run();
        } catch (Throwable error) {
            error.printStackTrace(System.out);
            check(name + " stopped early: " + error, false);
        }
    }

    private void expect(String name, int expected, int actual) {
        check(name + " (expected " + expected + ", got " + actual + ")", expected == actual);
    }

    private void check(String name, boolean passed) {
        log((passed ? "PASS " : "FAIL ") + name);
        if (!passed) failures.add(name);
    }

    private static void log(String message) {
        System.out.println("GAMEPLAY " + message);
    }
}
