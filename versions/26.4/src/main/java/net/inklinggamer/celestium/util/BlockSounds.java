package net.inklinggamer.celestium.util;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;

/** Gives a block's sounds the same methods that SoundType had before Minecraft 26.4. */
public record BlockSounds(BlockSoundSet set) {
    private static final SoundEvent SILENT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("intentionally_empty"));

    public static BlockSounds of(BlockState state, LevelReader world) {
        return new BlockSounds(state.getSounds(world));
    }

    public float getVolume() {
        return this.set.volume();
    }

    public float getPitch() {
        return this.set.pitch();
    }

    public SoundEvent getStepSound() {
        return this.set.stepSound().map(Holder::value).orElse(SILENT);
    }

    public SoundEvent getPlaceSound() {
        return this.set.placeSound().map(Holder::value).orElse(SILENT);
    }

    public SoundEvent getBreakSound() {
        return this.set.breakSound().map(Holder::value).orElse(SILENT);
    }
}
