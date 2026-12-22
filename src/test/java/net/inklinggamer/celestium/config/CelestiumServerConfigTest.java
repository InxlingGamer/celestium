package net.inklinggamer.celestium.config;

import java.util.ArrayList;
import java.util.List;

public final class CelestiumServerConfigTest {
    private static final CelestiumSettings DEFAULTS = CelestiumSettings.DEFAULTS;

    private CelestiumServerConfigTest() {
    }

    public static void main(String[] args) {
        check("the defaults match the documented values", DEFAULTS.equals(new CelestiumSettings(true, 16, true, true, 50, 20, 30, true, true, true, true, 128, true, true, true, true, true)));
        expect("the new file holds the defaults", CelestiumServerConfig.defaultFile(), DEFAULTS);
        check("the new file has a comment for everything", CelestiumServerConfig.defaultFile().lines()
                .allMatch(line -> line.isEmpty() || line.startsWith("#") || line.matches("[A-Za-z]+=(true|\\d+)")));

        String changed = "celestiumVision=false\nvisionRange=5\nwardenChanges=FALSE\ngrowthAura = false \ngrowthAuraRange: 500\ngrowthAuraSpeed=2\ngroundSlamCooldown=0\nanvilsWithoutLimit=false\ndropsNeverDespawn=false\ntreeFelling=false\n"
                + "veinMining=false\nveinMiningLimit=37\nareaMining=false\ndoubleJump=false\nglideBoost=false\nwallClimb=false\nsculkSymbiote=false\n";
        CelestiumSettings allChanged = new CelestiumSettings(false, 5, false, false, 500, 2, 0, false, false, false, false, 37, false, false, false, false, false);
        expect("every value can be changed", changed, allChanged);
        expect("Windows line ends and the mark of some editors do no harm", "﻿" + changed.replace("\n", "\r\n"), allChanged);

        expect("an empty file means all defaults", "", DEFAULTS, "'celestiumVision' is missing. Celestium uses the default: true",
                "'visionRange' is missing. Celestium uses the default: 16", "'wardenChanges' is missing. Celestium uses the default: true",
                "'growthAura' is missing. Celestium uses the default: true", "'growthAuraRange' is missing. Celestium uses the default: 50",
                "'growthAuraSpeed' is missing. Celestium uses the default: 20", "'groundSlamCooldown' is missing. Celestium uses the default: 30",
                "'anvilsWithoutLimit' is missing. Celestium uses the default: true", "'dropsNeverDespawn' is missing. Celestium uses the default: true",
                "'treeFelling' is missing. Celestium uses the default: true",
                "'veinMining' is missing. Celestium uses the default: true",
                "'veinMiningLimit' is missing. Celestium uses the default: 128",
                "'areaMining' is missing. Celestium uses the default: true",
                "'doubleJump' is missing. Celestium uses the default: true",
                "'glideBoost' is missing. Celestium uses the default: true",
                "'wallClimb' is missing. Celestium uses the default: true",
                "'sculkSymbiote' is missing. Celestium uses the default: true");
        for (String name : List.of("celestiumVision", "wardenChanges", "growthAura", "anvilsWithoutLimit", "dropsNeverDespawn", "treeFelling",
                "veinMining", "areaMining", "doubleJump", "glideBoost", "wallClimb", "sculkSymbiote")) {
            for (String value : List.of("", "yes", "0", "off", "true false", "wahr")) {
                expect(name + "=" + value, with(name, value), DEFAULTS, "'" + name + "' is '" + value + "', but it must be true or false. Celestium uses the default: true");
            }
        }
        wrongNumber("veinMiningLimit", 128, 1, 1024);
        wrongNumber("visionRange", 16, 1, 64);
        wrongNumber("growthAuraRange", 50, 1, 500);
        wrongNumber("growthAuraSpeed", 20, 2, 100);
        wrongNumber("groundSlamCooldown", 30, 0, 3600);
        expect("a wrong value does not touch the others", changed.replace("visionRange=5", "visionRange=far"), new CelestiumSettings(false, 16, false, false, 500, 2, 0, false, false, false, false, 37, false, false, false, false, false),
                "'visionRange' is 'far', but it must be a whole number from 1 to 64. Celestium uses the default: 16");
        expect("a spelling mistake", CelestiumServerConfig.defaultFile().replace("visionRange=16", "visionRagne=8"), DEFAULTS,
                "'visionRange' is missing. Celestium uses the default: 16", "there is no setting 'visionRagne'. Celestium ignores it.");
        expect("a damaged file", changed + "\\uZZZZ", DEFAULTS, "the file is damaged (Malformed \\uxxxx encoding.). Celestium uses the default for every setting.");

        check("a server cannot send a range that freezes the game", new CelestiumSettings(true, Integer.MAX_VALUE, true, true, 50, 20, 30, true, true, true).visionRange() == 64
                && new CelestiumSettings(true, -1, true, true, 50, 20, 30, true, true, true).visionRange() == 1);
    }

    private static void wrongNumber(String name, int fallback, int min, int max) {
        for (String value : List.of("", "far", "abc", "16.5", "1e2", "-1", "99999999999999999999", String.valueOf(min - 1), String.valueOf(max + 1))) {
            expect(name + "=" + value, with(name, value), DEFAULTS,
                    "'" + name + "' is '" + value + "', but it must be a whole number from " + min + " to " + max + ". Celestium uses the default: " + fallback);
        }
        expect(name + " takes its limits", with(name, String.valueOf(min)), null);
        expect(name + " takes its limits", with(name, String.valueOf(max)), null);
    }

    private static String with(String name, String value) {
        return CelestiumServerConfig.defaultFile().replaceAll("(?m)^" + name + "=.*$", name + "=" + value);
    }

    private static void expect(String scenario, String file, CelestiumSettings expected, String... expectedProblems) {
        List<String> problems = new ArrayList<>();
        CelestiumSettings settings = CelestiumServerConfig.parse(file, problems::add);
        check(scenario + ": " + settings, expected == null || expected.equals(settings));
        check(scenario + ": " + problems, problems.equals(List.of(expectedProblems)));
    }

    private static void check(String scenario, boolean condition) {
        if (!condition) {
            throw new AssertionError(scenario);
        }
    }
}
