package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;

/** Finds an outline color for ores of other mods: the color of the crystals in the texture, without the stone around them. */
final class OreTextureColor {
    private static final String[] HOSTS = {"stone", "deepslate", "netherrack", "end_stone", "blackstone", "basalt_side", "tuff", "granite", "diorite", "andesite"};
    /** How much a pixel may differ from a pixel of the stone and still count as stone, from 0 to 441. */
    private static final double SAME_STONE = 14.0D;
    private static final int MINIMUM_PIXELS = 6;
    /** Two ores closer than this are hard to tell apart. */
    private static final double TOO_SIMILAR = 60.0D;
    private static final int MINIMUM_BRIGHTNESS = 200;
    /** Resource packs can have huge textures. This many pixels per row are enough. */
    private static final int SAMPLES = 32;

    private OreTextureColor() {
    }

    static List<int[]> readHosts() {
        List<int[]> hosts = new ArrayList<>();
        for (String host : HOSTS) {
            int[] pixels = read(Identifier.withDefaultNamespace("block/" + host));
            // Stone matching ignores alpha and how often a shade occurs.
            hosts.add(Arrays.stream(pixels).map(pixel -> pixel & 0xffffff).distinct().toArray());
        }
        return hosts;
    }

    static OreColor of(Block block, String key, List<int[]> hosts) {
        OreColor color = fromPixels(read(texture(block)), hosts);
        return color == null ? fromName(key) : color;
    }

    /** The texture of the particles, which for ores is the texture of the block. */
    static Identifier texture(Block block) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(block.defaultBlockState()).sprite().contents().name();
    }

    private static int[] read(Identifier texture) {
        Identifier file = texture.withPath(path -> "textures/" + path + ".png");
        try (InputStream stream = Minecraft.getInstance().getResourceManager().open(file); NativeImage image = NativeImage.read(stream)) {
            // Animated textures have their frames below each other. The first one is enough.
            int size = Math.min(image.getWidth(), image.getHeight());
            int step = Math.max(1, size / SAMPLES);
            List<Integer> pixels = new ArrayList<>();
            for (int y = step / 2; y < size; y += step) {
                for (int x = step / 2; x < size; x += step) {
                    pixels.add(image.getPixel(x, y));
                }
            }
            return pixels.stream().mapToInt(Integer::intValue).toArray();
        } catch (IOException | RuntimeException exception) {
            Celestium.LOGGER.debug("No color from {}", file, exception);
            return new int[0];
        }
    }

    /** The average color of the pixels that do not belong to the stone, or null when there are too few. Strong colors count more. */
    static OreColor fromPixels(int[] texture, Collection<int[]> hosts) {
        List<Integer> ore = new ArrayList<>();
        for (int pixel : texture) {
            if (pixel >>> 24 > 127) {
                ore.add(pixel);
            }
        }
        List<Integer> best = ore;
        for (int[] host : hosts) {
            List<Integer> rest = ore.stream().filter(pixel -> !contains(host, pixel)).toList();
            if (rest.size() < best.size()) {
                best = rest;
            }
        }
        if (best.size() < MINIMUM_PIXELS) {
            return null;
        }

        double red = 0.0D, green = 0.0D, blue = 0.0D, total = 0.0D;
        for (int pixel : best) {
            int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
            int strongest = Math.max(r, Math.max(g, b));
            double weight = 8.0D + (strongest - Math.min(r, Math.min(g, b))) * strongest / 255.0D;
            red += r * weight;
            green += g * weight;
            blue += b * weight;
            total += weight;
        }
        return brighten(new OreColor((int) Math.round(red / total), (int) Math.round(green / total), (int) Math.round(blue / total)));
    }

    /** Always the same color for the same name. */
    static OreColor fromName(String key) {
        return fromHue((key.hashCode() & 1023) / 1024.0F, 0.75F);
    }

    /** The color itself, or the nearest shade that no other ore has. With very many ores, the shade that differs most. */
    static OreColor distinct(OreColor color, Collection<OreColor> used) {
        if (difference(color, used) >= TOO_SIMILAR) {
            return color;
        }
        OreColor best = color;
        int strongest = Math.max(1, Math.max(color.red(), Math.max(color.green(), color.blue())));
        float saturation = 1.0F - Math.min(color.red(), Math.min(color.green(), color.blue())) / (float) strongest;
        for (float strength : new float[] {Math.max(saturation, 0.45F), 0.9F, 0.25F}) {
            for (int step = 1; step <= 12; step++) {
                for (int direction = -1; direction <= 1; direction += 2) {
                    OreColor candidate = fromHue(hue(color) + direction * step / 24.0F, strength);
                    if (difference(candidate, used) >= TOO_SIMILAR) {
                        return candidate;
                    }
                    if (difference(candidate, used) > difference(best, used)) {
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    /** To the most similar color. */
    private static double difference(OreColor color, Collection<OreColor> used) {
        return used.stream().mapToDouble(other -> distance(color.red(), color.green(), color.blue(), other.red(), other.green(), other.blue())).min().orElse(Double.MAX_VALUE);
    }

    private static OreColor fromHue(float hue, float strength) {
        int color = Mth.hsvToRgb(Mth.positiveModulo(hue, 1.0F), strength, 1.0F);
        return new OreColor(color >> 16 & 255, color >> 8 & 255, color & 255);
    }

    /** From 0 to 1: red, yellow, green, cyan, blue, magenta. */
    private static float hue(OreColor color) {
        int strongest = Math.max(color.red(), Math.max(color.green(), color.blue()));
        float range = strongest - Math.min(color.red(), Math.min(color.green(), color.blue()));
        if (range == 0.0F) {
            return 0.0F;
        }
        float sixth = strongest == color.red() ? (color.green() - color.blue()) / range
                : strongest == color.green() ? 2.0F + (color.blue() - color.red()) / range : 4.0F + (color.red() - color.green()) / range;
        return Mth.positiveModulo(sixth / 6.0F, 1.0F);
    }

    /** Dark ores need a bright outline too. */
    private static OreColor brighten(OreColor color) {
        int strongest = Math.max(1, Math.max(color.red(), Math.max(color.green(), color.blue())));
        double factor = Math.max(1.0D, MINIMUM_BRIGHTNESS / (double) strongest);
        return new OreColor((int) Math.round(color.red() * factor), (int) Math.round(color.green() * factor), (int) Math.round(color.blue() * factor));
    }

    private static boolean contains(int[] host, int pixel) {
        for (int other : host) {
            if (distance(pixel >> 16 & 255, pixel >> 8 & 255, pixel & 255, other >> 16 & 255, other >> 8 & 255, other & 255) <= SAME_STONE) {
                return true;
            }
        }
        return false;
    }

    private static double distance(int r1, int g1, int b1, int r2, int g2, int b2) {
        return Math.sqrt((r1 - r2) * (r1 - r2) + (g1 - g2) * (g1 - g2) + (b1 - b2) * (b1 - b2));
    }
}
