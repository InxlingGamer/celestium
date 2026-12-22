package net.inklinggamer.celestium.client.xray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Which type an ore of another mod belongs to, and the color that is taken from its texture. */
public final class CelestiumOrePaletteTest {
    private CelestiumOrePaletteTest() {
    }

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertType("the tag names the material", "tin", "some_rock", "ores", "ores/tin");
        assertType("a material tag alone is enough", "tin", "tin_ore", "ores/tin");
        assertType("a Minecraft material wins", "iron", "strange_ore", "ores", "ores/aluminum", "ores/iron");
        assertType("without a material tag the name decides", "ruby", "deepslate_ruby_ore", "ores");
        assertType("the name may contain a stone", "tin", "tin_deepslate_ore", "ores");
        assertType("the name can lead to a Minecraft type", "iron", "end_stone_iron_ore", "ores");
        assertType("names with two words stay whole", "black_opal", "nether_black_opal_ore", "ores");
        assertType("a name of only stone words is kept", "end_ore", "end_ore", "ores");
        assertType("other blocks are no ores", null, "tin_block", "storage_blocks/tin");
        assertType("the tags about the rate and the ground do not count", null, "tin_thing", "ore_rates/dense", "ores_in_ground/stone");

        int[] stone = {0xff7d7d7d, 0xff747474, 0xff686868};
        int[] netherrack = {0xff612626, 0xff723232, 0xff501b1b};
        OreColor green = OreTextureColor.fromPixels(texture(stone, 0xff20c060), List.of(stone, netherrack));
        check("the stone does not count: " + green, green.equals(new OreColor(33, 200, 100)));
        OreColor yellow = OreTextureColor.fromPixels(texture(netherrack, 0xffe0d040), List.of(stone, netherrack));
        check("red netherrack does not count: " + yellow, yellow.equals(new OreColor(224, 208, 64)));
        check("plain stone has no color", OreTextureColor.fromPixels(texture(stone, 0xff747474), List.of(stone, netherrack)) == null);
        check("a missing texture has no color", OreTextureColor.fromPixels(new int[0], List.of(stone)) == null);
        check("transparent pixels do not count", OreTextureColor.fromPixels(new int[64], List.of(stone)) == null);

        List<OreColor> used = new ArrayList<>(List.of(new OreColor(196, 196, 196)));
        for (int i = 0; i < 60; i++) {
            OreColor color = OreTextureColor.distinct(new OreColor(200, 200, 205), used);
            check("color " + i + " is new: " + color, !used.contains(color));
            used.add(color);
        }
        OreColor free = new OreColor(10, 200, 10);
        check("a free color stays", OreTextureColor.distinct(free, used.subList(0, 1)).equals(free));
        check("the color of a name never changes", OreTextureColor.fromName("ruby").equals(OreTextureColor.fromName("ruby")));
    }

    /** Three quarters stone, one quarter ore. */
    private static int[] texture(int[] host, int ore) {
        int[] pixels = new int[256];
        Arrays.setAll(pixels, i -> i % 4 == 0 ? ore : host[i % host.length]);
        return pixels;
    }

    private static void assertType(String scenario, String expected, String name, String... tags) {
        String type = CelestiumOrePalette.typeOf(name, List.of(tags));
        check(scenario + ": expected " + expected + " but got " + type, java.util.Objects.equals(expected, type));
    }

    private static void check(String scenario, boolean passed) {
        if (!passed) {
            throw new AssertionError(scenario);
        }
    }
}
