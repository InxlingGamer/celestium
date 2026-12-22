package net.inklinggamer.celestium.player;

import net.minecraft.resources.Identifier;

import static net.inklinggamer.celestium.player.CelestiumSlamTarget.*;

public final class CelestiumSlamTargetTest {
    public static void main(String[] args) {
        Identifier overworld = Identifier.withDefaultNamespace("overworld");
        Identifier nether = Identifier.withDefaultNamespace("the_nether");
        Identifier dimension = Identifier.parse("example:worlds/sky");
        var regular = tag(dimension, 0);
        var below = tag(dimension, -1);
        check("celestium:slam_targets/example/worlds/sky", regular.location().toString());
        check("celestium:slam_targets_below_zero/example/worlds/sky", below.location().toString());
        check(regular, choose(dimension, 0, key -> true));
        check(below, choose(dimension, -1, key -> true));
        check(below, choose(dimension, -10, below::equals));
        check(regular, choose(dimension, -10, regular::equals));
        check(tag(nether, 0), choose(nether, -1, tag(nether, 0)::equals));
        check(tag(overworld, 0), choose(dimension, 50, below::equals));
        check(tag(overworld, -1), choose(dimension, -1, key -> false));

        check(new Colors(0xFFFF64C8, 0xFFFFB3E6), colors(Identifier.parse("minecraft:trial_chambers")));
        check(new Colors(0xFF29DFEB, 0xFFA9F1F7), colors(Identifier.parse("minecraft:ancient_city")));
        check(new Colors(0xFFFF9A2E, 0xFFFFD3A1), colors(Identifier.parse("minecraft:fortress")));
        Identifier village = Identifier.parse("example:villages/village_plains");
        check("hud.celestium.slam_target.example.villages.village_plains", nameKey(village));
        check("Village Plains", fallbackName(village));
        check("End City", fallbackName(Identifier.parse("minecraft:end_city")));
        Colors custom = colors(village);
        check(custom, colors(Identifier.parse(village.toString())));
        check(false, custom.equals(colors(Identifier.parse("other:villages/village_plains"))));
        check(255, custom.beam() >>> 24);
        check(255, custom.label() >>> 24);
        int min = 255;
        int max = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int channel = (custom.beam() >>> shift) & 255;
            min = Math.min(min, channel);
            max = Math.max(max, channel);
            check((channel + 256) / 2, (custom.label() >>> shift) & 255);
        }
        // Saturation 0.75 at full brightness: 255 * 0.25, cut to a whole number by Mth.hsvToArgb.
        check(63, min);
        check(255, max);
    }

    private static void check(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }
}
