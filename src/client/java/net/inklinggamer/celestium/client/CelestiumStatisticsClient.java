package net.inklinggamer.celestium.client;

import java.util.List;
import java.util.Map;
import net.inklinggamer.celestium.player.CelestiumStatistics;

/** Celestium's statistics of this player, as the server sent them last. Shown in the General tab of the Statistics screen. */
public final class CelestiumStatisticsClient {
    private static Map<String, Integer> counts = Map.of();
    /** Only servers with Celestium 1.3 or newer send them: without, the screen shows no Celestium rows. */
    private static boolean received;

    private CelestiumStatisticsClient() {
    }

    public static void receive(Map<String, Integer> sent) {
        counts = Map.copyOf(sent);
        received = true;
    }

    /** At every login, so a server without Celestium never shows the numbers of the last one. */
    public static void reset() {
        counts = Map.of();
        received = false;
    }

    public static boolean received() {
        return received;
    }

    public static int count(CelestiumStatistics.Stat stat) {
        return counts.getOrDefault(stat.key(), 0);
    }

    public static List<CelestiumStatistics.Stat> stats() {
        return List.of(CelestiumStatistics.Stat.values());
    }
}
