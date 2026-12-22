package net.inklinggamer.celestium.util;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** Minecraft 26.4 needs the level to look up a block's sounds. */
public final class BlockSounds {
    private BlockSounds() {
    }

    public static SoundType of(BlockState state, LevelReader world) {
        return state.getSoundType();
    }
}
