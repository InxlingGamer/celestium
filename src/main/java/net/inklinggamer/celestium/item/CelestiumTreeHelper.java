package net.inklinggamer.celestium.item;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.inklinggamer.celestium.util.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Which blocks the Celestium Axe fells with one click. The server fells exactly these, and the preview shows exactly these. */
public final class CelestiumTreeHelper {
    /** The same limit as vein mining. */
    public static final int MAX_TREE_BLOCKS = 128;
    /** How far the search goes on to find the crown of a tree with more than 128 logs, whose leaves start higher up. */
    private static final int MAX_SEARCH_BLOCKS = 2048;

    private CelestiumTreeHelper() {
    }

    /** Data pack tag celestium:tree_trunks: logs, wood, nether stems and the stem of huge mushrooms by default. */
    public static boolean isTrunk(BlockState state) {
        return state.is(ModTags.Blocks.TREE_TRUNKS);
    }

    /**
     * Data pack tag celestium:tree_crowns: leaves, wart blocks, shroomlights and mushroom caps by default.
     * Leaves placed by a player are persistent, so they never count.
     */
    public static boolean isCrown(BlockState state) {
        return state.is(ModTags.Blocks.TREE_CROWNS)
                && (!state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT));
    }

    /** Blocks that are remembered in celestium:placed_logs when a player places them. Vanilla leaves remember it themselves. */
    public static boolean isTrackedWhenPlaced(BlockState state) {
        return isTrunk(state) || isCrown(state) && !state.hasProperty(LeavesBlock.PERSISTENT);
    }

    /**
     * The tree of the clicked block: every block of the same kind connected to it (also diagonally), down to the lowest of them,
     * so a cut in the middle of the trunk or in a low branch also takes the stump. At most 128, nearest first.
     * For the crown the search looks at more of the trunk, so a big tree whose leaves start
     * above the first 128 logs is still a tree.
     * Nothing when the clicked block is no trunk, is excluded, or no natural crown touches the trunk (a house, a fallen log).
     *
     * @param excluded checks placement and permissions without keeping the mutable position
     */
    public static Tree findTree(Level level, BlockPos start, Predicate<BlockPos> excluded) {
        BlockState startState = level.getBlockState(start);
        if (!isTrunk(startState) || excluded.test(start)) {
            return null;
        }

        Block kind = startState.getBlock();
        BlockPos first = start.immutable();
        int floor = bottomOfTrunk(level, first, kind, excluded);

        List<BlockPos> trunk = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
        frontier.add(first);
        seen.add(first.asLong());
        Block crown = null;
        while (!frontier.isEmpty() && trunk.size() < MAX_SEARCH_BLOCKS) {
            if (trunk.size() == MAX_TREE_BLOCKS) {
                crown = mostCommonCrown(level, trunk, excluded);
                if (crown != null) {
                    break;
                }
            }
            BlockPos current = frontier.removeFirst();
            trunk.add(current);
            if (trunk.size() > MAX_TREE_BLOCKS) {
                // Beyond the first 128 the search only looks for the crown, and stops at the first one.
                crown = crownAroundLog(level, current, excluded, next);
                if (crown != null) {
                    break;
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        next.setWithOffset(current, dx, dy, dz);
                        if (next.getY() < floor || !seen.add(next.asLong()) || !level.isLoaded(next)) {
                            continue;
                        }
                        if (level.getBlockState(next).is(kind) && !excluded.test(next)) {
                            frontier.add(next.immutable());
                        }
                    }
                }
            }
        }

        if (crown == null && trunk.size() <= MAX_TREE_BLOCKS) {
            crown = mostCommonCrown(level, trunk, excluded);
        }
        return crown == null ? null : new Tree(kind, crown, List.copyOf(trunk.subList(0, Math.min(trunk.size(), MAX_TREE_BLOCKS))));
    }

    /**
     * The lowest block of the same kind connected to the start, among the first 128 found. Not only straight down: a branch of a
     * cherry tree can join the trunk above the clicked log, and the stump below must still go.
     */
    private static int bottomOfTrunk(Level level, BlockPos start, Block kind, Predicate<BlockPos> excluded) {
        int floor = start.getY();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(List.of(start));
        LongOpenHashSet seen = new LongOpenHashSet();
        seen.add(start.asLong());
        int visited = 0;
        while (!frontier.isEmpty() && visited < MAX_TREE_BLOCKS) {
            BlockPos pos = frontier.removeFirst();
            visited++;
            floor = Math.min(floor, pos.getY());
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (seen.add(next.asLong()) && level.isLoaded(next) && level.getBlockState(next).is(kind) && !excluded.test(next)) {
                    frontier.addLast(next.immutable());
                }
            }
        }
        return floor;
    }

    private static Block mostCommonCrown(Level level, List<BlockPos> blocks, Predicate<BlockPos> excluded) {
        Map<Block, Integer> counts = new HashMap<>();
        LongOpenHashSet counted = new LongOpenHashSet();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (BlockPos pos : blocks) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        next.setWithOffset(pos, dx, dy, dz);
                        if (!counted.add(next.asLong()) || !level.isLoaded(next)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(next);
                        if (isCrown(state) && !excluded.test(next)) {
                            counts.merge(state.getBlock(), 1, Integer::sum);
                        }
                    }
                }
            }
        }
        return mostCommon(counts);
    }

    private static Block crownAroundLog(Level level, BlockPos pos, Predicate<BlockPos> excluded, BlockPos.MutableBlockPos next) {
        // One log has 27 distinct positions, often with no crown at all.
        Map<Block, Integer> counts = null;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    next.setWithOffset(pos, dx, dy, dz);
                    if (!level.isLoaded(next)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(next);
                    if (isCrown(state) && !excluded.test(next)) {
                        if (counts == null) {
                            counts = new HashMap<>();
                        }
                        counts.merge(state.getBlock(), 1, Integer::sum);
                    }
                }
            }
        }
        return counts == null ? null : mostCommon(counts);
    }

    private static Block mostCommon(Map<Block, Integer> counts) {
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    /**
     * The sapling (or fungus, or mushroom) that grows this tree again, found by name, so trees of other mods that follow
     * the usual names work too: oak_leaves gives oak_sapling, mangrove_leaves mangrove_propagule, azalea_leaves azalea,
     * crimson_stem crimson_fungus, red_mushroom_block red_mushroom. Null when nothing fits.
     */
    public static Item saplingFor(Tree tree) {
        Identifier crown = BuiltInRegistries.BLOCK.getKey(tree.crown());
        Identifier trunk = BuiltInRegistries.BLOCK.getKey(tree.kind());
        List<Identifier> candidates = new ArrayList<>();
        addWithoutSuffix(candidates, crown, "_leaves", "_sapling", "_propagule", "");
        addWithoutSuffix(candidates, crown, "_mushroom_block", "_mushroom");
        addWithoutSuffix(candidates, trunk, "_stem", "_fungus");
        addWithoutSuffix(candidates, trunk, "_log", "_sapling", "_propagule");
        for (Identifier id : candidates) {
            Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item instanceof BlockItem) {
                return item;
            }
        }
        return null;
    }

    private static void addWithoutSuffix(List<Identifier> into, Identifier id, String suffix, String... replacements) {
        String path = id.getPath();
        if (!path.endsWith(suffix) || path.length() == suffix.length()) {
            return;
        }
        String base = path.substring(0, path.length() - suffix.length());
        for (String replacement : replacements) {
            into.add(Identifier.fromNamespaceAndPath(id.getNamespace(), base + replacement));
        }
    }

    /**
     * @param kind  the block of the trunk
     * @param crown the crown block that touches the trunk most often
     * @param blocks the trunk blocks the click breaks, the clicked one first
     */
    public record Tree(Block kind, Block crown, List<BlockPos> blocks) {
        /** The lowest blocks of the trunk, where saplings go. */
        public List<BlockPos> base() {
            int lowest = blocks.stream().mapToInt(BlockPos::getY).min().orElse(0);
            return blocks.stream().filter(pos -> pos.getY() == lowest).toList();
        }

        /** True for a 2x2 trunk, which gets four saplings. */
        public boolean hasSquareBase() {
            List<BlockPos> base = base();
            if (base.size() != 4) {
                return false;
            }
            int minX = base.stream().mapToInt(BlockPos::getX).min().orElse(0);
            int minZ = base.stream().mapToInt(BlockPos::getZ).min().orElse(0);
            return base.stream().allMatch(pos -> pos.getX() - minX <= 1 && pos.getZ() - minZ <= 1);
        }
    }
}
