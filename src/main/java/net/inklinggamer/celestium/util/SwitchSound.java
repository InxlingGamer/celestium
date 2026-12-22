package net.inklinggamer.celestium.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** The amethyst chime of a mode that was switched on (higher) or off (lower). Nobody but the player hears it. */
public final class SwitchSound {
    public static final float ON_PITCH = 1.4F;
    public static final float OFF_PITCH = 0.8F;
    /** Minecraft stores the chime very quietly. */
    private static final float VOLUME = 2.0F;

    private SwitchSound() {
    }

    /** [1.3] A Celestium item went dormant (break protection): the lowest pitch the game plays. */
    public static final float DORMANT_PITCH = 0.5F;

    public static void play(Player player, boolean on) {
        play(player, on ? ON_PITCH : OFF_PITCH);
    }

    public static void playDormant(Player player) {
        play(player, DORMANT_PITCH);
    }

    private static void play(Player player, float pitch) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSoundEntityPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.AMETHYST_BLOCK_CHIME),
                    SoundSource.PLAYERS, player, VOLUME, pitch, player.getRandom().nextLong()));
        } else {
            player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, VOLUME, pitch);
        }
    }
}
