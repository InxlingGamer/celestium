package net.inklinggamer.celestium.config;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.Celestium;

/** Reads config/celestium-server.properties every time a server or a singleplayer world starts. A wrong value never stops the game. */
public final class CelestiumServerConfig {
    private static final String NAME = "celestium-server.properties";

    private CelestiumServerConfig() {
    }

    public static void load() {
        CelestiumSettings.setServer(read());
    }

    private static CelestiumSettings read() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(NAME);
        try {
            if (Files.notExists(file)) {
                Files.writeString(file, defaultFile());
                return CelestiumSettings.DEFAULTS;
            }
            return parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), problem -> Celestium.LOGGER.warn("config/{}: {}", NAME, problem));
        } catch (IOException exception) {
            Celestium.LOGGER.warn("config/{} could not be read or created. Celestium uses the default for every setting.", NAME, exception);
            return CelestiumSettings.DEFAULTS;
        }
    }

    static CelestiumSettings parse(String text, Consumer<String> problems) {
        Properties values = new Properties();
        try {
            // Some editors put an invisible mark in front of the first line.
            values.load(new StringReader(text.startsWith("﻿") ? text.substring(1) : text));
        } catch (IOException | IllegalArgumentException exception) {
            problems.accept("the file is damaged (" + exception.getMessage() + "). Celestium uses the default for every setting.");
            return CelestiumSettings.DEFAULTS;
        }

        CelestiumSettings defaults = CelestiumSettings.DEFAULTS;
        CelestiumSettings settings = new CelestiumSettings(
                onOff(values, "celestiumVision", defaults.celestiumVision(), problems),
                number(values, "visionRange", defaults.visionRange(), 1, CelestiumSettings.MAX_VISION_RANGE, problems),
                onOff(values, "wardenChanges", defaults.wardenChanges(), problems),
                onOff(values, "growthAura", defaults.growthAura(), problems),
                number(values, "growthAuraRange", defaults.growthAuraRange(), 1, 500, problems),
                number(values, "growthAuraSpeed", defaults.growthAuraSpeed(), 2, 100, problems),
                number(values, "groundSlamCooldown", defaults.groundSlamCooldown(), 0, 3600, problems),
                onOff(values, "anvilsWithoutLimit", defaults.anvilsWithoutLimit(), problems),
                onOff(values, "dropsNeverDespawn", defaults.dropsNeverDespawn(), problems),
                onOff(values, "treeFelling", defaults.treeFelling(), problems),
                onOff(values, "veinMining", defaults.veinMining(), problems),
                number(values, "veinMiningLimit", defaults.veinMiningLimit(), 1, CelestiumSettings.MAX_VEIN_MINING_LIMIT, problems),
                onOff(values, "areaMining", defaults.areaMining(), problems),
                onOff(values, "doubleJump", defaults.doubleJump(), problems),
                onOff(values, "glideBoost", defaults.glideBoost(), problems),
                onOff(values, "wallClimb", defaults.wallClimb(), problems),
                onOff(values, "sculkSymbiote", defaults.sculkSymbiote(), problems)
        );
        // Every known setting was taken out above, so the rest are spelling mistakes.
        values.keySet().stream().map(Object::toString).sorted()
                .forEach(name -> problems.accept("there is no setting '" + name + "'. Celestium ignores it."));
        return settings;
    }

    private static boolean onOff(Properties values, String name, boolean fallback, Consumer<String> problems) {
        String value = take(values, name);
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.parseBoolean(value);
        }
        reportDefault(name, value, "true or false", fallback, problems);
        return fallback;
    }

    private static int number(Properties values, String name, int fallback, int min, int max, Consumer<String> problems) {
        String value = take(values, name);
        try {
            int number = value == null ? min - 1 : Integer.parseInt(value);
            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Reported below, like a number outside the limits.
        }
        reportDefault(name, value, "a whole number from " + min + " to " + max, fallback, problems);
        return fallback;
    }

    private static String take(Properties values, String name) {
        Object value = values.remove(name);
        return value == null ? null : value.toString().strip();
    }

    private static void reportDefault(String name, String value, String expected, Object fallback, Consumer<String> problems) {
        problems.accept((value == null ? "'" + name + "' is missing" : "'" + name + "' is '" + value + "', but it must be " + expected)
                + ". Celestium uses the default: " + fallback);
    }

    static String defaultFile() {
        CelestiumSettings defaults = CelestiumSettings.DEFAULTS;
        return """
                # Celestium server settings
                #
                # On a server, this file on the server decides. Players who join get its values automatically.
                # In singleplayer and LAN worlds, the file of the player who opens the world decides.
                #
                # After a change, restart the server, or leave the world and open it again.
                # A wrong or missing value does no harm: Celestium then uses the default and writes a line in the log.
                # To get the original file back, delete this one.


                # ---------- Celestium Vision (helmet) ----------

                # Can players see ores through walls with the Celestium Helmet? true or false.
                # With false, the helmet keeps its other abilities.
                # Default: %1$s
                celestiumVision=%1$s

                # How far Vision sees, in blocks in every direction. 1 to %2$s.
                # High values lower the frame rate of players who use Vision.
                # Default: %3$s
                visionRange=%3$s


                # ---------- Mining (pickaxe and shovel) ----------

                # Does the Celestium Pickaxe break a whole ore vein with one click? true or false.
                # With false, it mines one ore at a time.
                # Default: %12$s
                veinMining=%12$s

                # The most ores one click of vein mining breaks. 1 to %13$s. High values are more work for the server when a big vein breaks.
                # Below 20, the advancement Motherlode cannot be earned.
                # Default: %14$s
                veinMiningLimit=%14$s

                # Can the Celestium Pickaxe and Shovel mine 3x3? true or false.
                # With false, right-click does what it does with other tools.
                # Default: %15$s
                areaMining=%15$s


                # ---------- Warden ----------

                # Does Celestium change the Warden? true or false.
                # With true: it has a boss bar, arrows and other projectiles cannot hurt it below 70%% health,
                # and hitting it with a mace wears the mace down faster.
                # With false, it fights like the normal Warden. It always drops its Heart, which is needed to craft Celestium.
                # Default: %4$s
                wardenChanges=%4$s


                # ---------- Growth aura (hoe) ----------

                # Do crops grow faster around a player who holds the Celestium Hoe? true or false.
                # With false, the hoe still harvests and replants in 3x3.
                # Default: %5$s
                growthAura=%5$s

                # How far the aura reaches, in blocks to each side of the player. 1 to 500.
                # 50 means a square of 100x100 blocks, at any height. Crops only grow in chunks that the server keeps active.
                # Default: %6$s
                growthAuraRange=%6$s

                # How many times faster the crops grow. 2 to 100.
                # Default: %7$s
                growthAuraSpeed=%7$s


                # ---------- Ground slam (shovel) ----------

                # Seconds until the same player can slam again. 0 to 3600, 0 means no waiting.
                # Every slam searches for a Trial Chamber, which is work for the server, so very low values can cause lag.
                # Default: %8$s
                groundSlamCooldown=%8$s


                # ---------- Anvils ----------

                # Do anvils work without the "Too Expensive!" limit of 40 levels? true or false.
                # With true: for all items. With false: only for Celestium items.
                # If the mod Easy Anvils is installed, its own setting for this limit counts instead.
                # Default: %9$s
                anvilsWithoutLimit=%9$s

                # ---------- Dropped Celestium items ----------

                # Do dropped Celestium items stay on the ground until someone picks them up? true or false.
                # With false, they disappear after 5 minutes like other items.
                # Default: %10$s
                dropsNeverDespawn=%10$s


                # ---------- Tree felling (axe) ----------

                # Does the Celestium Axe fell a whole tree when you chop one log? true or false.
                # With false, it breaks one log at a time like other axes. Natural logs still drop double half of the time.
                # Celestium also leaves tree felling to another mod by itself when it sees that mod fell a tree.
                # Default: %11$s
                treeFelling=%11$s


                # ---------- Leggings, Elytra Chestplate and boots ----------

                # Can players double jump with the Celestium Leggings? true or false.
                # Default: %16$s
                doubleJump=%16$s

                # Can players boost their speed when they jump while gliding with the Elytra Chestplate and the Leggings? true or false.
                # Default: %17$s
                glideBoost=%17$s

                # Can players climb walls with the Celestium Boots? true or false.
                # Default: %18$s
                wallClimb=%18$s


                # ---------- Sculk Symbiote ----------

                # Does the Sculk Symbiote feed on XP? true or false.
                # With false, it gives no buffs, takes no XP and causes no Wither: it is only an item. Wardens still drop it.
                # Default: %19$s
                sculkSymbiote=%19$s
                """.formatted(defaults.celestiumVision(), CelestiumSettings.MAX_VISION_RANGE, defaults.visionRange(), defaults.wardenChanges(),
                defaults.growthAura(), defaults.growthAuraRange(), defaults.growthAuraSpeed(), defaults.groundSlamCooldown(), defaults.anvilsWithoutLimit(),
                defaults.dropsNeverDespawn(), defaults.treeFelling(), defaults.veinMining(), CelestiumSettings.MAX_VEIN_MINING_LIMIT,
                defaults.veinMiningLimit(), defaults.areaMining(), defaults.doubleJump(), defaults.glideBoost(), defaults.wallClimb(), defaults.sculkSymbiote());
    }
}
