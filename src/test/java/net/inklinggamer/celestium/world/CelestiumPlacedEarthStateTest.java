package net.inklinggamer.celestium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import java.util.List;

public final class CelestiumPlacedEarthStateTest {
    private static final BlockPos FIRST = new BlockPos(-12, -30, 400);

    public static void main(String[] args) {
        testPlacementAndRemoval();
        testPistonChain();
        testSingleAndEmptyMoves();
        testCodec();
    }

    private static void testPlacementAndRemoval() {
        CelestiumPlacedEarthState state = new CelestiumPlacedEarthState();
        state.set(FIRST, true);
        check(state.isDirty() && state.isPlayerPlaced(FIRST), "Placement must mark the position");
        state.setDirty(false);
        state.set(FIRST, true);
        check(!state.isDirty() && state.size() == 1, "Duplicate placement must leave the state unchanged");
        check(state.remove(FIRST) && state.isDirty() && state.isEmpty(), "Removal must consume the mark");
        state.setDirty(false);
        check(!state.remove(FIRST) && !state.isDirty(), "Missing marks must leave the state unchanged");
        state.set(FIRST, true);
        state.set(FIRST, false);
        check(!state.isPlayerPlaced(FIRST), "Replacement must clear the mark");
    }

    private static void testPistonChain() {
        CelestiumPlacedEarthState state = new CelestiumPlacedEarthState();
        BlockPos second = FIRST.east();
        BlockPos third = second.east();
        BlockPos fourth = third.east();
        state.set(FIRST, true);
        state.set(third, true);
        state.move(List.of(FIRST, second, third), Direction.EAST);
        check(state.size() == 2 && state.isPlayerPlaced(second) && state.isPlayerPlaced(fourth),
                "Push must preserve the gap between marks");
        state.move(List.of(fourth, third, second), Direction.WEST);
        check(state.size() == 2 && state.isPlayerPlaced(FIRST) && state.isPlayerPlaced(third),
                "Pull must restore the original marks");
    }

    private static void testSingleAndEmptyMoves() {
        CelestiumPlacedEarthState state = new CelestiumPlacedEarthState();
        state.move(List.of(FIRST), Direction.UP);
        check(state.isEmpty() && !state.isDirty(), "Moving an empty set must do nothing");
        state.set(FIRST, true);
        state.move(List.of(FIRST), Direction.UP);
        check(state.size() == 1 && state.isPlayerPlaced(FIRST.above()), "Single mark must move up");
        state.move(List.of(FIRST), Direction.UP);
        check(state.isEmpty(), "An unmarked source must clear a stale destination mark");
    }

    private static void testCodec() {
        CelestiumPlacedEarthState state = new CelestiumPlacedEarthState();
        state.set(FIRST, true);
        state.set(BlockPos.ZERO, true);
        Tag encoded = CelestiumPlacedEarthState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        check(encoded instanceof LongArrayTag, "Positions must be stored in one long array");
        CelestiumPlacedEarthState decoded = CelestiumPlacedEarthState.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        check(decoded.size() == 2 && decoded.isPlayerPlaced(FIRST) && decoded.isPlayerPlaced(BlockPos.ZERO),
                "Saved positions must survive a round trip");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
