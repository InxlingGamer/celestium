package net.inklinggamer.celestium.player;

import it.unimi.dsi.fastutil.HashCommon;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.function.Predicate;

/** Built-in styles. The structure tags can also point to any other structure. */
public enum CelestiumSlamTarget {
    TRIAL_CHAMBER("trial_chambers", 0xFFFF64C8, 0xFFFFB3E6, "trial_chamber"),
    ANCIENT_CITY("ancient_city", 0xFF29DFEB, 0xFFA9F1F7, "ancient_city"),
    NETHER_FORTRESS("fortress", 0xFFFF9A2E, 0xFFFFD3A1, "nether_fortress");

    private static final Identifier OVERWORLD = Identifier.withDefaultNamespace("overworld");
    private static final String MESSAGE = "message.celestium.celestium_shovel_";
    private final Identifier id;
    private final Colors colors;
    private final String notFoundKey;

    CelestiumSlamTarget(String path, int beam, int label, String name) {
        this.id = Identifier.withDefaultNamespace(path);
        this.colors = new Colors(beam, label);
        this.notFoundKey = MESSAGE + name + "_not_found";
    }

    public Identifier id() {
        return id;
    }

    public int beamColor() {
        return colors.beam();
    }

    public String nameKey() {
        return nameKey(id);
    }

    public static TagKey<Structure> tag(Identifier dimension, int blockY) {
        String prefix = blockY < 0 ? "slam_targets_below_zero/" : "slam_targets/";
        return TagKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Celestium.MOD_ID,
                prefix + dimension.getNamespace() + "/" + dimension.getPath()));
    }

    public static TagKey<Structure> choose(Identifier dimension, int blockY, Predicate<TagKey<Structure>> exists) {
        if (blockY < 0) {
            TagKey<Structure> below = tag(dimension, blockY);
            if (exists.test(below)) {
                return below;
            }
        }
        TagKey<Structure> regular = tag(dimension, 0);
        return exists.test(regular) ? regular : tag(OVERWORLD, blockY);
    }

    public record Colors(int beam, int label) {}

    public static Colors colors(Identifier id) {
        for (CelestiumSlamTarget target : values()) {
            if (target.id.equals(id)) {
                return target.colors;
            }
        }
        // Mix the high and low bits so numbered variants get distinct hues.
        int hash = HashCommon.murmurHash3(id.toString().hashCode());
        int beam = Mth.hsvToArgb((hash & 0xffffff) / 16777216.0F, 0.75F, 1.0F, 255);
        // Average each channel with 255, rounding up.
        int label = 0xff808080 + ((beam & 0xfefefe) >>> 1);
        return new Colors(beam, label);
    }

    static String nameKey(Identifier id) {
        return "hud.celestium.slam_target." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    static String fallbackName(Identifier id) {
        String path = id.getPath();
        StringBuilder name = new StringBuilder();
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("[_.-]+")) {
            if (!word.isEmpty()) {
                if (!name.isEmpty()) {
                    name.append(' ');
                }
                name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return name.isEmpty() ? path : name.toString();
    }

    public static MutableComponent displayName(Identifier id) {
        return Component.translatableWithFallback(nameKey(id), fallbackName(id));
    }

    public static Component notFound(HolderSet<Structure> candidates) {
        if (candidates.size() != 1) {
            return Component.translatable(MESSAGE + "no_target_found");
        }
        Identifier id = candidates.get(0).unwrapKey().orElseThrow().identifier();
        for (CelestiumSlamTarget target : values()) {
            if (target.id.equals(id)) {
                return Component.translatable(target.notFoundKey);
            }
        }
        return Component.translatable(MESSAGE + "target_not_found", displayName(id).withColor(colors(id).label() & 0xffffff));
    }
}
