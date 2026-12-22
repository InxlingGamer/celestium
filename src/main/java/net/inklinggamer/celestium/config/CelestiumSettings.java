package net.inklinggamer.celestium.config;

import net.minecraft.world.level.Level;

/** What a server allows and how strong it is. The server reads it from its config file and sends it to every player who joins. */
public record CelestiumSettings(
        boolean celestiumVision,
        int visionRange,
        boolean wardenChanges,
        boolean growthAura,
        int growthAuraRange,
        int growthAuraSpeed,
        int groundSlamCooldown,
        boolean anvilsWithoutLimit,
        boolean dropsNeverDespawn,
        boolean treeFelling,
        boolean veinMining,
        int veinMiningLimit,
        boolean areaMining,
        boolean doubleJump,
        boolean glideBoost,
        boolean wallClimb,
        boolean sculkSymbiote
) {
    public static final int MAX_VISION_RANGE = 64;
    public static final int MAX_VEIN_MINING_LIMIT = 1024;
    public static final CelestiumSettings DEFAULTS = new CelestiumSettings(
            true, 16, true, true, 50, 20, 30, true, true, true, true, 128, true, true, true, true, true);

    // Two values, because in singleplayer the server and the client run in the same game.
    private static volatile CelestiumSettings server = DEFAULTS;
    private static volatile CelestiumSettings client = DEFAULTS;

    public CelestiumSettings {
        // Also protects players from a server that sends nonsense: the game would freeze while it searches for ores.
        visionRange = Math.clamp(visionRange, 1, MAX_VISION_RANGE);
        veinMiningLimit = Math.clamp(veinMiningLimit, 1, MAX_VEIN_MINING_LIMIT);
    }

    public CelestiumSettings(boolean celestiumVision, int visionRange, boolean wardenChanges, boolean growthAura,
                             int growthAuraRange, int growthAuraSpeed, int groundSlamCooldown, boolean anvilsWithoutLimit,
                             boolean dropsNeverDespawn, boolean treeFelling) {
        this(celestiumVision, visionRange, wardenChanges, growthAura, growthAuraRange, growthAuraSpeed, groundSlamCooldown,
                anvilsWithoutLimit, dropsNeverDespawn, treeFelling, DEFAULTS.veinMining(), DEFAULTS.veinMiningLimit(),
                DEFAULTS.areaMining(), DEFAULTS.doubleJump(), DEFAULTS.glideBoost(), DEFAULTS.wallClimb(), DEFAULTS.sculkSymbiote());
    }

    /** The settings of the server that runs in this game. */
    public static CelestiumSettings server() {
        return server;
    }

    /** The settings of the server that this player is on. The defaults on a server without Celestium. */
    public static CelestiumSettings client() {
        return client;
    }

    public static CelestiumSettings of(Level level) {
        return level.isClientSide() ? client : server;
    }

    public static void setServer(CelestiumSettings settings) {
        server = settings;
    }

    public static void setClient(CelestiumSettings settings) {
        client = settings;
    }
}
