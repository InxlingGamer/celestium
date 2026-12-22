package net.inklinggamer.celestium.player;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumAxeHelper;
import net.inklinggamer.celestium.item.CelestiumTreeHelper;
import net.inklinggamer.celestium.item.CelestiumTreeHelper.Tree;
import net.inklinggamer.celestium.util.BlockSounds;
import net.inklinggamer.celestium.world.CelestiumPlacedLogState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

public final class CelestiumTreeFellingManager {
    /**
     * Steps from the trunk that still belong to its crown. Leaves have their own limit of 6 in the game; the hats of huge
     * fungi are wider, and their wart blocks hang down at the edge: a hat can be 13 blocks tall, and gaps in its walls make the way
     * from the stem longer. 12 left the lowest wart blocks of some tall hats.
     */
    private static final int CROWN_DISTANCE = 20;
    private static final int MAX_CROWN_BLOCKS = 4096;
    private static final int MAX_JOBS = 64;
    private static final int BLOCKS_PER_TICK = 32;
    private static final int MAX_TICKS = 200;
    private static final ThreadLocal<Boolean> FELLING = ThreadLocal.withInitial(() -> false);
    private static final Set<UUID> REPLANT_DISABLED = new HashSet<>();
    private static final ArrayDeque<DecayJob> JOBS = new ArrayDeque<>();
    /** Kinds of trunk that another mod fells by itself. Celestium leaves those trees to it until the server stops. */
    private static final Set<Block> LEFT_TO_OTHER_MODS = new HashSet<>();

    private CelestiumTreeFellingManager() {
    }

    public static void clear() {
        FELLING.remove();
        REPLANT_DISABLED.clear();
        JOBS.clear();
        LEFT_TO_OTHER_MODS.clear();
    }

    public static void tickServer(MinecraftServer server) {
        REPLANT_DISABLED.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        JOBS.removeIf(DecayJob::tickAndCheckFinished);
    }

    public static void setAutoReplant(ServerPlayer player, boolean enabled) {
        if (enabled) {
            REPLANT_DISABLED.remove(player.getUUID());
        } else {
            REPLANT_DISABLED.add(player.getUUID());
        }
    }

    public static boolean isAutoReplant(ServerPlayer player) {
        return !REPLANT_DISABLED.contains(player.getUUID());
    }

    public static boolean isFellingAvailable() {
        return CelestiumSettings.server().treeFelling();
    }

    /** True after another mod felled a tree of this kind while Celestium was about to. */
    public static boolean isLeftToOtherMod(Block kind) {
        return LEFT_TO_OTHER_MODS.contains(kind);
    }

    private static boolean canFell(ServerPlayer player, ItemStack tool) {
        return isFellingAvailable() && !FELLING.get() && CelestiumAxeHelper.isActiveAxe(tool)
                && !player.isShiftKeyDown() && player.level() instanceof ServerLevel;
    }

    private static Predicate<BlockPos> excluded(ServerPlayer player, ServerLevel level) {
        CelestiumPlacedLogState placed = CelestiumPlacedLogState.get(level);
        return pos -> placed.isPlayerPlaced(pos)
                || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                || !level.mayInteract(player, pos);
    }

    public static List<BlockPos> previewFor(ServerPlayer player, BlockPos pos) {
        if (!canFell(player, player.getMainHandItem())) {
            return List.of();
        }
        ServerLevel level = (ServerLevel) player.level();
        double range = player.blockInteractionRange() + 1.0;
        if (pos.distToCenterSqr(player.getX(), player.getEyeY(), player.getZ()) > range * range || !level.isLoaded(pos)) {
            return List.of();
        }
        if (isLeftToOtherMod(level.getBlockState(pos).getBlock())) {
            return List.of();
        }
        Tree tree = CelestiumTreeHelper.findTree(level, pos, excluded(player, level));
        return tree == null || tree.blocks().size() < 2 ? List.of() : tree.blocks();
    }

    public record Plan(ServerLevel level, BlockPos clicked, Tree tree, Set<BlockPos> crown) {
    }

    /** The clicked log can be the only connection between two branches. */
    public static Plan beforeBreak(ServerPlayer player, BlockPos pos, ItemStack heldTool) {
        if (!canFell(player, heldTool)) {
            return null;
        }
        ServerLevel level = (ServerLevel) player.level();
        if (isLeftToOtherMod(level.getBlockState(pos).getBlock())) {
            return null;
        }
        Predicate<BlockPos> excluded = excluded(player, level);
        Tree tree = CelestiumTreeHelper.findTree(level, pos, excluded);
        if (tree == null) {
            return null;
        }
        Set<BlockPos> crown = findCrown(tree.blocks(), next -> level.isLoaded(next)
                && CelestiumTreeHelper.isCrown(level.getBlockState(next)) && !excluded.test(next));
        return new Plan(level, pos.immutable(), tree, Set.copyOf(crown));
    }

    /**
     * Use the same number of steps for the cut tree and for trunks that still hold part of its crown. Diagonal steps count too: the walls
     * of a huge mushroom cap and loose wart blocks touch the rest only at an edge. Leaves still decay only when the game says so.
     */
    private static Set<BlockPos> findCrown(Collection<BlockPos> trunks, Predicate<BlockPos> candidate) {
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(trunks);
        LongOpenHashSet seen = new LongOpenHashSet();
        for (BlockPos trunk : trunks) {
            seen.add(trunk.asLong());
        }
        Set<BlockPos> crown = new HashSet<>();
        for (int step = 0; step < CROWN_DISTANCE && !frontier.isEmpty(); step++) {
            for (int left = frontier.size(); left > 0; left--) {
                BlockPos pos = frontier.removeFirst();
                for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                    if (seen.add(next.asLong()) && candidate.test(next)) {
                        BlockPos accepted = next.immutable();
                        crown.add(accepted);
                        if (crown.size() == MAX_CROWN_BLOCKS) {
                            return crown;
                        }
                        frontier.addLast(accepted);
                    }
                }
            }
        }
        return crown;
    }

    public static void afterBreak(ServerPlayer player, ServerPlayerGameMode gameMode, Plan plan) {
        ServerLevel level = plan.level();
        Tree tree = plan.tree();
        // Check the whole tree before taking even one log from another mod's harvest.
        for (BlockPos target : tree.blocks()) {
            if (!target.equals(plan.clicked()) && !level.getBlockState(target).is(tree.kind())) {
                leaveFellingToOtherMod(tree.kind());
                return;
            }
        }

        FELLING.set(true);
        try {
            for (BlockPos target : tree.blocks()) {
                if (target.equals(plan.clicked())) {
                    continue;
                }
                if (!CelestiumAxeHelper.isActiveAxe(player.getMainHandItem())) {
                    break;
                }
                BlockState state = level.getBlockState(target);
                if (!state.is(tree.kind())) {
                    leaveFellingToOtherMod(tree.kind());
                    return;
                }
                if (gameMode.destroyBlock(target)) {
                    celestium$playSecondaryBreakSound(player, target, state);
                }
            }
        } finally {
            FELLING.remove();
        }
        CelestiumStatistics.add(player, CelestiumStatistics.Stat.TREES_FELLED, 1);

        if (isAutoReplant(player)) {
            replant(player, plan);
        }
        Set<BlockPos> crown = new HashSet<>(plan.crown());
        crown.removeIf(pos -> !level.isLoaded(pos) || !CelestiumTreeHelper.isCrown(level.getBlockState(pos)));
        if (!crown.isEmpty()) {
            if (JOBS.size() >= MAX_JOBS) {
                JOBS.removeFirst();
            }
            JOBS.addLast(new DecayJob(level, crown));
        }
    }

    /** Only this kind: another mod may fell oak trees but not huge mushrooms, and then Celestium still fells those. */
    private static void leaveFellingToOtherMod(Block kind) {
        if (LEFT_TO_OTHER_MODS.add(kind)) {
            Celestium.LOGGER.info("Another mod felled a tree of {} with the Celestium Axe, so Celestium leaves those trees to it until the server stops.",
                    BuiltInRegistries.BLOCK.getKey(kind));
        }
    }

    private static void replant(ServerPlayer player, Plan plan) {
        if (!(CelestiumTreeHelper.saplingFor(plan.tree()) instanceof BlockItem item)) {
            return;
        }
        List<ItemStack> stacks = new ArrayList<>(player.getInventory().getNonEquipmentItems());
        stacks.add(player.getOffhandItem());
        stacks.removeIf(stack -> !stack.is(item));
        int count = stacks.stream().mapToInt(ItemStack::getCount).sum();
        if (count == 0) {
            return;
        }

        ServerLevel level = plan.level();
        BlockState sapling = item.getBlock().defaultBlockState();
        List<BlockPos> spots = plan.tree().base().stream()
                .filter(pos -> canPlant(player, level, pos, sapling))
                .sorted(Comparator.comparingDouble(plan.clicked()::distSqr))
                .toList();
        int limit = count >= 4 && spots.size() == 4 && plan.tree().hasSquareBase() ? 4 : 1;
        for (int i = 0; i < Math.min(limit, spots.size()); i++) {
            BlockPos spot = spots.get(i);
            if (level.setBlockAndUpdate(spot, sapling)) {
                var sound = BlockSounds.of(sapling, level);
                level.playSound(null, spot, sound.getPlaceSound(), SoundSource.BLOCKS,
                        (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
                level.gameEvent(player, GameEvent.BLOCK_PLACE, spot);
                if (!player.isCreative()) {
                    stacks.stream().filter(stack -> !stack.isEmpty()).findFirst().ifPresent(stack -> stack.shrink(1));
                }
            }
        }
    }

    private static boolean canPlant(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState sapling) {
        BlockState state = level.getBlockState(pos);
        return (state.isAir() || state.canBeReplaced()) && !state.getFluidState().isSource()
                && sapling.canSurvive(level, pos) && level.mayInteract(player, pos);
    }

    private static void celestium$playSecondaryBreakSound(ServerPlayer player, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return;
        }

        var soundGroup = BlockSounds.of(state, player.level());
        if (soundGroup == null || soundGroup.getVolume() <= 0.0F) {
            return;
        }

        player.level().playSound(
                null,
                pos,
                soundGroup.getBreakSound(),
                SoundSource.BLOCKS,
                soundGroup.getVolume(),
                soundGroup.getPitch()
        );
    }

    private static final class DecayJob {
        private final ServerLevel level;
        private final Set<BlockPos> crown;
        private final ArrayList<BlockPos> eligible = new ArrayList<>();
        private int ticks;

        private DecayJob(ServerLevel level, Set<BlockPos> crown) {
            this.level = level;
            this.crown = crown;
        }

        private boolean tickAndCheckFinished() {
            CelestiumPlacedLogState placed = CelestiumPlacedLogState.get(level);
            eligible.clear();
            boolean needsSupportCheck = false;
            var iterator = crown.iterator();
            while (iterator.hasNext()) {
                BlockPos pos = iterator.next();
                if (!level.isLoaded(pos) || placed.isPlayerPlaced(pos)) {
                    iterator.remove();
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                if (!CelestiumTreeHelper.isCrown(state)) {
                    iterator.remove();
                } else if (state.getBlock() instanceof LeavesBlock) {
                    // Vanilla may need several ticks to update the distance from a log.
                    if (state.getValue(LeavesBlock.DISTANCE) == LeavesBlock.DECAY_DISTANCE) {
                        eligible.add(pos);
                    }
                } else {
                    needsSupportCheck = true;
                    eligible.add(pos);
                }
            }
            if (ticks == 0 && needsSupportCheck) {
                Set<BlockPos> held = supportedCrown(placed);
                crown.removeAll(held);
                eligible.removeAll(held);
            }

            for (int i = 0; i < BLOCKS_PER_TICK && !eligible.isEmpty(); i++) {
                int index = level.getRandom().nextInt(eligible.size());
                BlockPos pos = eligible.get(index);
                eligible.set(index, eligible.getLast());
                eligible.removeLast();
                crown.remove(pos);
                decay(pos);
            }
            ticks++;
            return crown.isEmpty() || ticks >= MAX_TICKS;
        }

        private Set<BlockPos> supportedCrown(CelestiumPlacedLogState placed) {
            Set<BlockPos> trunks = new HashSet<>();
            BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
            for (BlockPos pos : crown) {
                // Match betweenClosed so trunks enter the set in the same order.
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            next.setWithOffset(pos, dx, dy, dz);
                            if (!crown.contains(next) && level.isLoaded(next)
                                    && CelestiumTreeHelper.isTrunk(level.getBlockState(next))
                                    && !placed.isPlayerPlaced(next) && !trunks.contains(next)) {
                                trunks.add(next.immutable());
                            }
                        }
                    }
                }
            }
            Set<BlockPos> held = findCrown(trunks, crown::contains);
            // Only blocks without a vanilla distance need our estimate of support.
            held.removeIf(pos -> level.getBlockState(pos).getBlock() instanceof LeavesBlock);
            return held;
        }

        private void decay(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof LeavesBlock) {
                state.randomTick(level, pos, level.getRandom());
            } else if (CelestiumTreeHelper.isCrown(state)) {
                Block.dropResources(state, level, pos);
                level.removeBlock(pos, false);
            }
        }
    }
}
