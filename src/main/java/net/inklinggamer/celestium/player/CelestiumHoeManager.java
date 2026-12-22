package net.inklinggamer.celestium.player;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.CelestiumHoeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CelestiumHoeManager {
    private static final Map<UUID, ActiveHolder> ACTIVE_HOLDERS = new HashMap<>();

    private CelestiumHoeManager() {
    }

    public static void register() {
        // The bush normally consumes the interaction before the hoe can use it.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player.isSpectator() || !CelestiumHoeHelper.isActiveHoe(player.getItemInHand(hand))) {
                return InteractionResult.PASS;
            }

            BlockPos pos = hit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.SWEET_BERRY_BUSH) || !CelestiumHoeHelper.isRipe(level, pos, state)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide() || harvestAndReplant((ServerLevel) level, player, hand, pos)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    /** Player and mob data must not carry over into the next world. */
    public static void clear() {
        ACTIVE_HOLDERS.clear();
    }

    public static void tickServer(MinecraftServer server) {
        ACTIVE_HOLDERS.entrySet().removeIf(entry -> server.getPlayerList().getPlayer(entry.getKey()) == null);
    }

    public static void tickPlayer(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !isCelestiumHoeHeldForAura(player)) {
            ACTIVE_HOLDERS.remove(player.getUUID());
            return;
        }

        ACTIVE_HOLDERS.put(player.getUUID(), new ActiveHolder(player.level().dimension(), player.getX(), player.getZ()));
    }

    public static boolean isCelestiumHoeHeldForAura(Player player) {
        return CelestiumHoeHelper.isActiveHoe(player.getMainHandItem())
                || CelestiumHoeHelper.isActiveHoe(player.getOffhandItem());
    }

    public static boolean shouldApplyGrowthBoost(ServerLevel world, BlockPos pos, BlockState state) {
        return !ACTIVE_HOLDERS.isEmpty() && CelestiumSettings.server().growthAura()
                && CelestiumHoeHelper.isGrowthBoostedCrop(state) && isCropGrowthBoosted(world, pos);
    }

    /** Growth steps that the aura made, for the statistic of the nearest player whose aura reaches the crop. */
    public static void creditGrowth(ServerLevel world, BlockPos pos, int steps) {
        UUID nearest = null;
        double best = Double.MAX_VALUE;
        for (Map.Entry<UUID, ActiveHolder> entry : ACTIVE_HOLDERS.entrySet()) {
            ActiveHolder holder = entry.getValue();
            if (holder.worldKey().equals(world.dimension()) && isWithinGrowthAura(holder.x(), holder.z(), pos)) {
                double distance = Math.abs(pos.getX() + 0.5D - holder.x()) + Math.abs(pos.getZ() + 0.5D - holder.z());
                if (distance < best) {
                    best = distance;
                    nearest = entry.getKey();
                }
            }
        }
        ServerPlayer player = nearest == null ? null : world.getServer().getPlayerList().getPlayer(nearest);
        if (player != null) {
            CelestiumStatistics.add(player, CelestiumStatistics.Stat.CROP_GROWTH_BOOSTED, steps);
        }
    }

    public static boolean isCropGrowthBoosted(ServerLevel world, BlockPos pos) {
        return anyHolderBoostsCrop(world.dimension(), pos, ACTIVE_HOLDERS.values());
    }

    static boolean anyHolderBoostsCrop(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> worldKey, BlockPos pos, Iterable<ActiveHolder> holders) {
        for (ActiveHolder holder : holders) {
            if (holder.worldKey().equals(worldKey) && isWithinGrowthAura(holder.x(), holder.z(), pos)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isWithinGrowthAura(double playerX, double playerZ, BlockPos pos) {
        int range = CelestiumSettings.server().growthAuraRange();
        return Math.abs((pos.getX() + 0.5D) - playerX) <= range
                && Math.abs((pos.getZ() + 0.5D) - playerZ) <= range;
    }

    public static boolean harvestAndReplant(ServerLevel world, Player player, InteractionHand hand, BlockPos centerPos) {
        ItemStack tool = player.getItemInHand(hand);
        List<BlockPos> targets = CelestiumHoeHelper.getHarvestTargets(world, centerPos);
        if (targets.isEmpty()) {
            return false;
        }

        boolean harvestedAny = false;
        for (BlockPos targetPos : targets) {
            if (tool.isEmpty() || CelestiumGear.isDormant(tool)) {
                break;
            }

            BlockState state = world.getBlockState(targetPos);
            if (!CelestiumHoeHelper.isRipe(world, targetPos, state)) {
                continue;
            }

            if (!world.mayInteract(player, targetPos)) {
                continue;
            }

            // Harvesting replaces the crop without breaking it, so claim mods have to be asked explicitly.
            BlockEntity blockEntity = world.getBlockEntity(targetPos);
            if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, targetPos, state, blockEntity)) {
                PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(world, player, targetPos, state, blockEntity);
                continue;
            }

            boolean berries = state.is(Blocks.SWEET_BERRY_BUSH);
            if (berries) {
                state.useWithoutItem(world, player, new BlockHitResult(Vec3.atCenterOf(targetPos), Direction.UP, targetPos, false));
            } else {
                harvestCrop(world, player, tool, targetPos, state, blockEntity);
            }
            if (!player.isCreative()) {
                tool.hurtAndBreak(1, player, hand);
            }
            if (!berries) {
                PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, player, targetPos, state, blockEntity);
            }
            harvestedAny = true;
        }

        return harvestedAny;
    }

    private static void harvestCrop(ServerLevel world, Player player, ItemStack tool, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        List<ItemStack> drops = player.isCreative() ? List.of() : Block.getDrops(state, world, pos, blockEntity, player, tool);
        BlockState replant = CelestiumHoeHelper.getReplantState(state);
        ItemStack seed = replant.getCloneItemStack(world, pos, false);
        if (seed.isEmpty() || (!player.isCreative() && !consumeSeed(drops, player, seed.getItem()))) {
            replant = Blocks.AIR.defaultBlockState();
        }

        world.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        if (state.is(Blocks.PITCHER_CROP) && CelestiumHoeHelper.isUpperPitcher(world.getBlockState(pos.above()))) {
            // A shape update here would break the lower half before we replace it.
            world.setBlock(pos.above(), Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
        world.setBlock(pos, replant, Block.UPDATE_ALL);
        world.playSound(null, pos, SoundEvents.CROP_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);

        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) {
                Block.popResource(world, pos, drop);
            }
        }
    }

    private static boolean consumeSeed(List<ItemStack> drops, Player player, Item seed) {
        for (ItemStack drop : drops) {
            if (takeOne(drop, seed)) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (takeOne(stack, seed)) {
                return true;
            }
        }
        return takeOne(player.getOffhandItem(), seed);
    }

    private static boolean takeOne(ItemStack stack, Item item) {
        if (stack.isEmpty() || !stack.is(item)) {
            return false;
        }
        stack.shrink(1);
        return true;
    }

    record ActiveHolder(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> worldKey, double x, double z) {
    }
}
