package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.client.xray.GameVersion;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.player.CelestiumSpearManager;
import net.inklinggamer.celestium.player.CelestiumSwordManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.count;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.player;
import static net.inklinggamer.celestium.client.ReleaseBlockerClientGameTest.read;

/** Last durability point, repair, and dropped items in Survival. */
public final class GearSafetyClientGameTest implements FabricClientGameTest {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-server.properties");
    private final List<String> failures = new ArrayList<>();
    private final List<Float> chimes = new CopyOnWriteArrayList<>();
    private ClientGameTestContext context;
    private TestServerContext server;
    private int checks;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        context.runOnClient(client -> {
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(6);
            GameVersion.onSound(client, sound -> {
                if (sound.getIdentifier().getPath().equals("block.amethyst_block.chime")) chimes.add(sound.getPitch());
            });
        });
        context.getInput().resizeWindow(854, 480);
        try {
            Files.deleteIfExists(FILE);
            TestWorldSave save;
            try (var world = context.worldBuilder().create()) {
                server = world.getServer();
                save = world.getWorldSave();
                run("gamerule spawn_mobs false", "gamerule natural_health_regeneration false", "gamerule random_tick_speed 0",
                        "gamemode survival @a", "fill -16 79 -16 16 79 16 stone", "fill -16 80 -16 16 100 16 air",
                        "tp @a 0.5 80 0.5 0 0", "time set midnight");
                context.waitTicks(40);
                mining();
                armor();
                falling();
                weaponsAndRepair();
                abilities();
                look();
                hazards();
                despawn(true);
            }
            Files.writeString(FILE, Files.readString(FILE).replace("dropsNeverDespawn=true", "dropsNeverDespawn=false"));
            try (var world = save.open()) {
                server = world.getServer();
                context.waitTicks(40);
                despawn(false);
            }
        } catch (IOException error) {
            throw new AssertionError("Gear safety config or hotbar screenshot", error);
        } finally {
            System.out.println("GEAR SAFETY " + checks + " checks, " + (checks - failures.size()) + " passed, " + failures.size() + " failed");
            try {
                Files.deleteIfExists(FILE);
            } catch (IOException error) {
                throw new AssertionError("Could not clean up " + FILE, error);
            }
        }
        if (!failures.isEmpty()) throw new AssertionError("Gear safety failed:\n - " + String.join("\n - ", failures));
    }

    private void mining() {
        run("fill 1 80 2 2 80 2 stone");
        chimes.clear();
        for (int x : List.of(1, 2)) {
            onServer((p, level) -> {
                if (x == 1) p.setItemSlot(EquipmentSlot.MAINHAND, worn(ModItems.CELESTIUM_PICKAXE, 2));
                BlockPos pos = new BlockPos(x, 80, 2);
                boolean broken = p.gameMode.destroyBlock(pos);
                ItemStack held = p.getMainHandItem();
                check("stone " + x + " broken with one point left (" + held.getDamageValue() + " damage)",
                        broken && level.isEmptyBlock(pos) && held.is(ModItems.CELESTIUM_PICKAXE)
                                && held.getDamageValue() == held.getMaxDamage() - 1 && CelestiumGear.isDormant(held));
            });
            context.waitTicks(8);
            check("one low chime total after stone " + x + ": " + chimes, chimes.equals(List.of(0.5F)));
        }
        run("fill 1 80 4 12 80 4 iron_ore", "fill 1 80 -3 5 80 -3 iron_ore", "fill -5 79 1 -3 79 3 clay",
                "fill -3 79 -3 -1 79 -1 farmland", "fill -3 80 -3 -1 80 -1 wheat[age=7]");
        onServer((p, level) -> {
            p.setItemSlot(EquipmentSlot.MAINHAND, worn(ModItems.CELESTIUM_PICKAXE, 3));
            p.gameMode.destroyBlock(new BlockPos(1, 80, 4));
            int gone = 12 - count(level, 1, 80, 4, 12, 80, 4, Blocks.IRON_ORE);
            ItemStack pick = p.getMainHandItem();
            check("12-ore vein stopped at dormancy after " + gone + " ores", gone > 0 && gone <= 3
                    && pick.is(ModItems.CELESTIUM_PICKAXE) && CelestiumGear.isDormant(pick));
            BlockPos ore = new BlockPos(1, 80, -3);
            p.gameMode.destroyBlock(ore);
            check("dormant pickaxe breaks only the center without loot", level.isEmptyBlock(ore)
                    && count(level, 1, 80, -3, 5, 80, -3, Blocks.IRON_ORE) == 4
                    && level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(ore).inflate(1)).isEmpty());
            var stone = Blocks.STONE.defaultBlockState();
            check("dormant pickaxe mines like a hand", pick.getDestroySpeed(stone) == 1 && !pick.isCorrectToolForDrops(stone));
            ItemStack active = new ItemStack(ModItems.CELESTIUM_PICKAXE);
            check("active pickaxe mines stone at speed 12 with drops", active.getDestroySpeed(stone) == 12 && active.isCorrectToolForDrops(stone));

            ItemStack shovel = worn(ModItems.CELESTIUM_SHOVEL, 1);
            CelestiumShovelHelper.setAreaMiningEnabled(shovel, true);
            p.setItemSlot(EquipmentSlot.MAINHAND, shovel);
            BlockPos clay = new BlockPos(-4, 79, 2);
            CelestiumShovelManager.beginMiningSelection(p, clay, Direction.UP);
            p.gameMode.destroyBlock(clay);
            check("dormant shovel digs one of nine", level.isEmptyBlock(clay) && count(level, -5, 79, 1, -3, 79, 3, Blocks.CLAY) == 8);
            ItemStack hoe = worn(ModItems.CELESTIUM_HOE, 1);
            p.setItemSlot(EquipmentSlot.MAINHAND, hoe);
            BlockPos crop = new BlockPos(-2, 80, -2);
            p.gameMode.useItemOn(p, level, hoe, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(crop), Direction.UP, crop, false));
            int ripe = 0;
            for (BlockPos pos : BlockPos.betweenClosed(crop.offset(-1, 0, -1), crop.offset(1, 0, 1))) {
                var state = level.getBlockState(pos);
                if (state.is(Blocks.WHEAT) && state.getValue(CropBlock.AGE) == 7) ripe++;
            }
            check("dormant hoe leaves all nine crops ripe (" + ripe + ")", ripe == 9);
        });
        run("kill @e[type=item]", "clear @p");
    }

    // Vanilla caps the displayed attributes at 30 and 20. Also measure the full set's additive modifiers before those caps.
    private static double points(AttributeInstance attribute) {
        return attribute.getModifiers().stream().filter(m -> m.operation() == AttributeModifier.Operation.ADD_VALUE)
                .mapToDouble(AttributeModifier::amount).sum();
    }

    private List<Double> stats() {
        return server.computeOnServer(mc -> {
            ServerPlayer p = player(mc);
            return List.of(points(p.getAttribute(Attributes.ARMOR)), points(p.getAttribute(Attributes.ARMOR_TOUGHNESS)),
                    p.getAttributeValue(Attributes.MAX_HEALTH), p.getAttributeValue(Attributes.ARMOR), p.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        });
    }

    private void armor() {
        run("item replace entity @p armor.head with celestium:celestium_helmet", "item replace entity @p armor.chest with celestium:celestium_chestplate",
                "item replace entity @p armor.legs with celestium:celestium_leggings", "item replace entity @p armor.feet with celestium:celestium_boots");
        context.waitTicks(5);
        var full = stats();
        check("full set [armor, toughness, max health, capped armor, capped toughness] " + full, full.equals(List.of(37d, 24d, 30d, 30d, 20d)));
        for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS)) {
            onServer((p, level) -> {
                ItemStack piece = p.getItemBySlot(slot);
                piece.setDamageValue(piece.getMaxDamage() - 1);
            });
            context.waitTicks(2);
            var paused = stats();
            int loss = slot == EquipmentSlot.CHEST ? 13 : 10;
            check(slot + " dormant loses " + loss + " armor: " + paused, paused.get(0) == full.get(0) - loss && paused.get(3) == full.get(0) - loss);
            check(slot + " dormant toughness and health: " + paused, paused.get(1) == full.get(1) - 6 && paused.get(4) == full.get(1) - 6
                    && paused.get(2) == full.get(2) - (slot == EquipmentSlot.CHEST ? 10 : 0));
            onServer((p, level) -> p.getItemBySlot(slot).setDamageValue(0));
            context.waitTicks(2);
            check(slot + " repair restores full set", stats().equals(full));
        }
        run("clear @p", "effect clear @p");
    }

    private void falling() {
        onServer((p, level) -> {
            ItemStack boots = worn(ModItems.CELESTIUM_BOOTS, 1);
            boots.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FEATHER_FALLING), 5);
            p.setItemSlot(EquipmentSlot.FEET, boots);
        });
        for (boolean dormant : List.of(true, false)) {
            onServer((p, level) -> {
                if (!dormant) p.getItemBySlot(EquipmentSlot.FEET).setDamageValue(0);
                p.setHealth(20);
            });
            context.waitTicks(4);
            run("tp @p 0.5 90 0.5");
            context.waitTicks(40);
            onServer((p, level) -> check("10-block fall with " + (dormant ? "dormant" : "active") + " Feather Falling V, health " + p.getHealth(),
                    p.onGround() && p.getY() == 80 && (dormant ? p.getHealth() < 20 : p.getHealth() == 20)));
        }
        run("clear @p");
    }


    private static Mob zombie(ServerLevel level) {
        Mob target = GameVersion.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        target.snapTo(0.5, 80, 2.5);
        target.setNoAi(true);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        level.addFreshEntity(target);
        return target;
    }

    private void weaponsAndRepair() {
        onServer((p, level) -> {
            ItemStack sword = worn(ModItems.CELESTIUM_SWORD, 1);
            sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 10);
            p.setItemSlot(EquipmentSlot.MAINHAND, sword);
        });
        context.waitTicks(25);
        float dormantDamage = swordHit();
        check("dormant Sharpness X hit dealt " + dormantDamage, dormantDamage > 0 && dormantDamage <= 1);
        context.waitTicks(20);
        onServer((p, level) -> {
            Mob target = zombie(level);
            target.setHealth(1);
            p.attack(target);
            Object state = ((Map<?, ?>) read(CelestiumSwordManager.class, null, "STATES")).get(p.getUUID());
            check("dormant sword kill gives no Rage", !target.isAlive()
                    && (state == null || ((List<?>) read(state.getClass(), state, "rageExpirations")).isEmpty()));
            target.discard();
            p.getMainHandItem().setDamageValue(0);
        });
        context.waitTicks(25);
        float activeDamage = swordHit();
        check("active Sharpness X hit dealt " + activeDamage, activeDamage >= 15 && activeDamage > dormantDamage);

        run("kill @e[type=experience_orb]");
        onServer((p, level) -> {
            ItemStack spear = worn(ModItems.CELESTIUM_SPEAR, 1);
            spear.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
            p.setItemSlot(EquipmentSlot.MAINHAND, spear);
        });
        context.waitTicks(25);
        spearHit(false);
        onServer((p, level) -> ExperienceOrb.award(level, p.position(), 20));
        context.waitTicks(40);
        onServer((p, level) -> {
            ItemStack spear = p.getMainHandItem();
            check("XP repaired the dormant spear (" + spear.getDamageValue() + " damage)",
                    CelestiumGear.isActive(spear, ModItems.CELESTIUM_SPEAR) && spear.getDamageValue() < spear.getMaxDamage() - 1);
            AnvilMenu menu = new AnvilMenu(0, p.getInventory());
            ItemStack pick = worn(ModItems.CELESTIUM_PICKAXE, 1);
            menu.getSlot(0).set(pick);
            menu.getSlot(1).set(new ItemStack(ModItems.CELESTIUM));
            menu.createResult();
            ItemStack result = menu.getSlot(2).getItem();
            check("one Celestium repairs a dormant pickaxe in an anvil", result.is(ModItems.CELESTIUM_PICKAXE)
                    && result.getDamageValue() < pick.getMaxDamage() - 1);
        });
        spearHit(true);
        run("clear @p", "effect clear @p");
    }

    private float swordHit() {
        return server.computeOnServer(mc -> {
            ServerPlayer p = player(mc);
            Mob target = zombie(mc.overworld());
            check("fully charged grounded sword hit against unarmored zombie",
                    p.onGround() && p.getAttackStrengthScale(0.5F) == 1 && target.getAttributeValue(Attributes.ARMOR) == 0);
            float before = target.getHealth();
            p.attack(target);
            float damage = before - target.getHealth();
            target.discard();
            return damage;
        });
    }

    private void spearHit(boolean active) {
        onServer((p, level) -> {
            Mob target = GameVersion.COW.create(level, EntitySpawnReason.COMMAND);
            target.snapTo(0.5, 80, 2.5);
            level.addFreshEntity(target);
            float before = target.getHealth();
            p.attack(target);
            check((active ? "repaired spear applies" : "dormant spear skips") + " stun and Wither",
                    target.getHealth() < before && CelestiumSpearManager.isStunned(target) == active && target.hasEffect(MobEffects.WITHER) == active);
            target.discard();
        });
    }

    private void abilities() {
        onServer((p, level) -> {
            p.setItemSlot(EquipmentSlot.HEAD, worn(ModItems.CELESTIUM_HELMET, 1));
            p.setItemSlot(EquipmentSlot.CHEST, worn(ModItems.CELESTIUM_CHESTPLATE, 1));
            p.setHealth(6);
        });
        run("fill -1 80 -1 1 81 1 water");
        context.waitTicks(2);
        onServer((p, level) -> {
            check("submerged dormant helmet gives no Water Breathing", p.isUnderWater() && !p.hasEffect(MobEffects.WATER_BREATHING));
            check("dormant chestplate gives no Regeneration at low health", p.getHealth() <= 6 && !p.hasEffect(MobEffects.REGENERATION));
            p.setHealth(20);
        });
        context.runOnClient(client -> GameVersion.setOverlayMessage(client, Component.empty()));
        context.getInput().pressKey(InputConstants.getKey("key.keyboard.x"));
        context.waitTicks(5);
        context.runOnClient(client -> {
            Object hud = GameVersion.hud(client);
            Component message = (Component) read(hud.getClass(), hud, "overlayMessageString");
            check("Vision stays off with the dormant message: " + message.getString(),
                    message.getString().equals(Component.translatable("message.celestium.celestium_xray_dormant").getString())
                            && !(boolean) read(CelestiumXrayController.class, null, "xrayEnabledByPlayer"));
        });
        run("fill -6 80 -6 6 82 6 air replace water", "clear @p", "tp @p 0.5 80 0.5 0 0");
        onServer((p, level) -> p.setItemSlot(EquipmentSlot.LEGS, worn(ModItems.CELESTIUM_LEGGINGS, 1)));
        context.waitTicks(20);
        double ground = context.computeOnClient(client -> client.player.getY());
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        context.waitTicks(3);
        context.getInput().holdKeyFor(options -> options.keyJump, 2);
        double peak = 0;
        for (int i = 0; i < 30; i++) {
            context.waitTick();
            peak = Math.max(peak, context.computeOnClient(client -> client.player.getY()) - ground);
        }
        check("dormant leggings allow only a normal jump, peak " + peak, peak > 0.8 && peak < 1.4);
        run("clear @p", "fill -2 80 3 2 90 3 stone", "tp @p 0.5 80 2.6 0 0");
        onServer((p, level) -> p.setItemSlot(EquipmentSlot.FEET, worn(ModItems.CELESTIUM_BOOTS, 1)));
        context.waitTicks(10);
        context.getInput().holdKey(options -> options.keyShift);
        context.getInput().holdKey(options -> options.keyUp);
        try {
            context.waitTicks(30);
            onServer((p, level) -> check("dormant boots stay at the base of the wall", p.getZ() > 2.65 && p.getY() == 80));
        } finally {
            context.getInput().releaseKey(options -> options.keyUp);
            context.getInput().releaseKey(options -> options.keyShift);
        }
        run("clear @p", "tp @p 0.5 80 0.5 0 0");
        onServer((p, level) -> {
            ItemStack wings = worn(ModItems.CELESTIUM_ELYTRA_CHESTPLATE, 1);
            p.setItemSlot(EquipmentSlot.CHEST, wings);
            check("dormant elytra chestplate cannot glide", !LivingEntity.canGlideUsing(wings, EquipmentSlot.CHEST)
                    && LivingEntity.canGlideUsing(new ItemStack(ModItems.CELESTIUM_ELYTRA_CHESTPLATE), EquipmentSlot.CHEST));
        });
    }

    private void look() throws IOException {
        run("clear @p");
        context.waitTicks(10);
        BufferedImage empty = ImageIO.read(GameVersion.takeScreenshot(context, "gear-empty").toFile());
        onServer((p, level) -> {
            p.getInventory().setItem(3, new ItemStack(ModItems.CELESTIUM_PICKAXE));
            p.getInventory().setItem(4, worn(ModItems.CELESTIUM_PICKAXE, 1));
        });
        context.waitTicks(15);
        BufferedImage bar = ImageIO.read(GameVersion.takeScreenshot(context, "gear-pickaxes").toFile());
        int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
        int center = context.computeOnClient(client -> client.getWindow().getGuiScaledWidth() / 2) * scale;
        // Use the active icon's silhouette for both slots. Skip the durability bar at the bottom.
        long active = 0;
        long dormant = 0;
        int pixels = 0;
        for (int y = bar.getHeight() - 19 * scale; y < bar.getHeight() - 6 * scale; y++) {
            for (int x = center - 28 * scale; x < center - 12 * scale; x++) {
                int value = brightness(bar.getRGB(x, y));
                if (Math.abs(value - brightness(empty.getRGB(x, y))) < 12) continue;
                active += value;
                dormant += brightness(bar.getRGB(x + 20 * scale, y));
                pixels++;
            }
        }
        check("hotbar dormant brightness " + (100.0 * dormant / active) + "% over " + pixels + " pixels",
                pixels > 20 * scale * scale && dormant > 0 && dormant <= active * 0.75);
        for (boolean shift : List.of(false, true)) {
            if (shift) context.getInput().holdShift();
            try {
                context.waitTick();
                context.runOnClient(client -> {
                    String line = Component.translatable("tooltip.celestium.dormant").getString();
                    for (int slot : List.of(3, 4)) {
                        ItemStack pick = client.player.getInventory().getItem(slot);
                        var lines = Screen.getTooltipFromItem(client, pick).stream().map(Component::getString).toList();
                        check("slot " + slot + " dormant tooltip with Shift=" + shift, pick.is(ModItems.CELESTIUM_PICKAXE)
                                && lines.contains(line) == (slot == 4));
                    }
                });
            } finally {
                if (shift) context.getInput().releaseShift();
            }
        }
        run("clear @p");

        // The enchantment shimmer is off while dormant and back after the repair (user, 2026-12-18).
        onServer((p, level) -> {
            ItemStack pick = worn(ModItems.CELESTIUM_PICKAXE, 1);
            pick.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), 5);
            boolean dormantFoil = pick.hasFoil();
            pick.setDamageValue(pick.getMaxDamage() - 2);
            check("enchanted pickaxe shimmer: dormant " + dormantFoil + ", two points left " + pick.hasFoil(), !dormantFoil && pick.hasFoil());
        });
    }

    private static int brightness(int rgb) {
        return ((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255);
    }


    private ItemEntity drop(ItemStack stack, double x, double y, double z) {
        return server.computeOnServer(mc -> {
            ServerLevel level = mc.overworld();
            ItemEntity entity = new ItemEntity(level, x, y, z, stack);
            entity.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(entity);
            return entity;
        });
    }

    private void hazards() {
        // Keep the floor intact so the distance measures blast knockback, not falling into a crater.
        run("fill 8 79 -2 12 79 2 obsidian");
        Vec3 center = new Vec3(10.5, 80, 0.5);
        ItemEntity ingot = drop(new ItemStack(ModItems.CELESTIUM), center.x, center.y, center.z);
        ItemEntity pick = drop(worn(ModItems.CELESTIUM_PICKAXE, 1), center.x, center.y, center.z);
        ItemEntity diamond = drop(new ItemStack(Items.DIAMOND), center.x, center.y, center.z);
        run("summon tnt 10.5 80 0.5 {fuse:1s}");
        context.waitTicks(20);
        onServer((p, level) -> {
            check("TNT destroys diamond", diamond.isRemoved());
            for (ItemEntity item : List.of(ingot, pick)) {
                double distance = item.position().distanceTo(center);
                check("TNT leaves " + item.getItem() + " in place, moved " + distance, item.isAlive() && distance <= 0.1);
            }
        });
        run("setblock -9 78 0 stone", "setblock -9 79 0 sand", "setblock -9 80 0 cactus");
        ItemEntity cactusIngot = drop(new ItemStack(ModItems.CELESTIUM), -8.5, 81.5, 0.5);
        ItemEntity cactusDiamond = drop(new ItemStack(Items.DIAMOND), -8.5, 81.5, 0.5);
        context.waitTicks(100);
        onServer((p, level) -> check("100 ticks on cactus, ingot alive=" + cactusIngot.isAlive() + ", diamond alive=" + cactusDiamond.isAlive(),
                level.getBlockState(new BlockPos(-9, 80, 0)).is(Blocks.CACTUS) && cactusIngot.isAlive() && cactusDiamond.isRemoved()));

        int min = server.computeOnServer(mc -> mc.overworld().getMinY());
        run("fill 4 " + min + " 4 10 " + (min + 5) + " 6 air");
        ItemEntity shallow = drop(new ItemStack(ModItems.WARDEN_HEART), 5.5, 80, 5.5);
        ItemEntity deep = drop(new ItemStack(ModItems.WARDEN_HEART), 7.5, 80, 5.5);
        ItemEntity lost = drop(new ItemStack(Items.DIAMOND), 9.5, 80, 5.5);
        onServer((p, level) -> {
            shallow.setPos(5.5, min - 10, 5.5);
            deep.setPos(7.5, min - 100, 5.5);
            lost.setPos(9.5, min - 100, 5.5);
        });
        context.waitTicks(120);
        onServer((p, level) -> {
            check("heart from 10 below floats and glows at " + shallow.getY(), shallow.isAlive() && shallow.getY() >= min
                    && shallow.isNoGravity() && shallow.hasGlowingTag());
            check("heart from 100 below returns to " + deep.getY(), deep.isAlive() && deep.getY() >= min && deep.getY() < level.getMaxY());
            check("diamond from 100 below is removed", lost.isRemoved());
        });
        run("fill -10 80 8 -6 80 12 stone", "setblock -8 80 10 lava");
        ItemEntity heart = drop(new ItemStack(ModItems.WARDEN_HEART), -7.5, 81.5, 10.5);
        ItemEntity fireproof = drop(new ItemStack(ModItems.CELESTIUM), -7.5, 81.5, 10.5);
        context.waitTicks(100);
        onServer((p, level) -> check("lava burns the Warden Heart but spares the ingot", heart.isRemoved() && fireproof.isAlive()));
        run("kill @e[type=item]");
    }

    private void despawn(boolean enabled) {
        ItemEntity ingot = drop(new ItemStack(ModItems.CELESTIUM), 0.5, 80, 8.5);
        ItemEntity diamond = drop(new ItemStack(Items.DIAMOND), 2.5, 80, 8.5);
        onServer((p, level) -> {
            var source = level.getServer().createCommandSourceStack().withSuppressedOutput();
            for (ItemEntity item : List.of(ingot, diamond)) {
                level.getServer().getCommands().performPrefixedCommand(source, "data merge entity " + item.getUUID() + " {Age:5990s}");
            }
            check("dropsNeverDespawn=" + enabled + " aged both items",
                    CelestiumSettings.server().dropsNeverDespawn() == enabled && diamond.getAge() == 5990 && ingot.getAge() == 5990);
        });
        context.waitTicks(40);
        onServer((p, level) -> check("dropsNeverDespawn=" + enabled + " after 40 ticks, ingot alive=" + ingot.isAlive()
                + ", diamond alive=" + diamond.isAlive(), diamond.isRemoved() && ingot.isAlive() == enabled));
        run("kill @e[type=item]");
    }

    private static ItemStack worn(Item item, int remaining) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - remaining);
        return stack;
    }

    private void run(String... commands) {
        for (String command : commands) server.runCommand(command);
    }

    private void onServer(BiConsumer<ServerPlayer, ServerLevel> action) {
        server.runOnServer(mc -> action.accept(player(mc), mc.overworld()));
    }

    private void check(String name, boolean passed) {
        checks++;
        System.out.println("GEAR SAFETY " + (passed ? "PASS " : "FAIL ") + name);
        if (!passed) failures.add(name);
    }
}
