package net.inklinggamer.celestium.player;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Celestium's numbers in the Statistics screen. Not registered as vanilla statistics on purpose: Fabric syncs that registry,
 * so one new entry would make a server with Celestium 1.3 refuse players with Celestium 1.2.0. Saved with the player instead
 * and sent only to clients that know the packet, when they open the Statistics screen.
 */
public final class CelestiumStatistics {
    public enum Stat {
        ORES_VEIN_MINED("ores_vein_mined"),
        TREES_FELLED("trees_felled"),
        STRUCTURES_FOUND("structures_found"),
        CROP_GROWTH_BOOSTED("crop_growth_boosted"),
        RAGE_GAINED("rage_gained");

        private final String key;

        Stat(String key) {
            this.key = key;
        }

        /** The name in the saved data and the packet; the text is stat.celestium.(key). */
        public String key() {
            return key;
        }
    }

    /** By name, so numbers of a later Celestium survive a world opened with this one. */
    private static final AttachmentType<Map<String, Integer>> COUNTS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "statistics"),
            builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath()
    );

    private CelestiumStatistics() {
    }

    public static void initialize() {
        // Loads the class, so the attachment type exists before any player is read.
    }

    public static void add(ServerPlayer player, Stat stat, int amount) {
        if (amount <= 0) {
            return;
        }
        Map<String, Integer> counts = new HashMap<>(player.getAttachedOrElse(COUNTS, Map.of()));
        // Like vanilla statistics, stops at the highest int instead of turning negative.
        counts.merge(stat.key(), amount, (old, added) -> (int) Math.min(Integer.MAX_VALUE, (long) old + added));
        player.setAttached(COUNTS, Map.copyOf(counts));
    }

    public static Map<String, Integer> counts(ServerPlayer player) {
        return player.getAttachedOrElse(COUNTS, Map.of());
    }
}
