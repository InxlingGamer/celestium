package net.inklinggamer.celestium.client.xray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Every ore that Celestium Vision knows, with its type and color. Ores of other mods are found by their tags c:ores and c:ores/(material). */
public final class CelestiumOrePalette {
    /**
     * The colorblind-safe preset: told apart with protanopia, deuteranopia and tritanopia too (simulated, CIEDE2000),
     * among the ores that lie in the same place, and each still looks like its ore and stays bright on dark stone with all three.
     * Smallest difference 10.7 (the default colors: 4.1, copper and redstone with deuteranopia). Coal and ancient debris never lie together.
     */
    private static final Map<String, OreColor> COLORBLIND = Map.of(
            "coal", new OreColor(204, 121, 167),
            "iron", new OreColor(255, 255, 255),
            "copper", new OreColor(230, 159, 0),
            "gold", new OreColor(240, 228, 66),
            "redstone", new OreColor(255, 92, 92),
            "lapis", new OreColor(110, 123, 255),
            "emerald", new OreColor(68, 187, 153),
            "diamond", new OreColor(153, 221, 255),
            "quartz", new OreColor(255, 255, 255),
            "netherite_scrap", new OreColor(204, 121, 167));

    private static final List<OreType> MINECRAFT_TYPES = List.of(
            new OreType("coal", new OreColor(125, 0, 150), Blocks.COAL_ORE),
            new OreType("iron", new OreColor(196, 196, 196), Blocks.IRON_ORE),
            new OreType("copper", new OreColor(242, 105, 0), Blocks.COPPER_ORE),
            new OreType("gold", new OreColor(255, 215, 0), Blocks.GOLD_ORE),
            new OreType("redstone", new OreColor(255, 48, 48), Blocks.REDSTONE_ORE),
            new OreType("lapis", new OreColor(38, 97, 156), Blocks.LAPIS_ORE),
            new OreType("emerald", new OreColor(0, 214, 96), Blocks.EMERALD_ORE),
            new OreType("diamond", new OreColor(102, 255, 255), Blocks.DIAMOND_ORE),
            new OreType("quartz", new OreColor(245, 245, 245), Blocks.NETHER_QUARTZ_ORE),
            new OreType("netherite_scrap", new OreColor(168, 0, 159), Blocks.ANCIENT_DEBRIS));
    private static final Map<Block, String> MINECRAFT_ORES = Map.ofEntries(
            Map.entry(Blocks.COAL_ORE, "coal"),
            Map.entry(Blocks.DEEPSLATE_COAL_ORE, "coal"),
            Map.entry(Blocks.IRON_ORE, "iron"),
            Map.entry(Blocks.DEEPSLATE_IRON_ORE, "iron"),
            Map.entry(Blocks.COPPER_ORE, "copper"),
            Map.entry(Blocks.DEEPSLATE_COPPER_ORE, "copper"),
            Map.entry(Blocks.GOLD_ORE, "gold"),
            Map.entry(Blocks.DEEPSLATE_GOLD_ORE, "gold"),
            Map.entry(Blocks.NETHER_GOLD_ORE, "gold"),
            Map.entry(Blocks.REDSTONE_ORE, "redstone"),
            Map.entry(Blocks.DEEPSLATE_REDSTONE_ORE, "redstone"),
            Map.entry(Blocks.LAPIS_ORE, "lapis"),
            Map.entry(Blocks.DEEPSLATE_LAPIS_ORE, "lapis"),
            Map.entry(Blocks.EMERALD_ORE, "emerald"),
            Map.entry(Blocks.DEEPSLATE_EMERALD_ORE, "emerald"),
            Map.entry(Blocks.DIAMOND_ORE, "diamond"),
            Map.entry(Blocks.DEEPSLATE_DIAMOND_ORE, "diamond"),
            Map.entry(Blocks.NETHER_QUARTZ_ORE, "quartz"),
            Map.entry(Blocks.ANCIENT_DEBRIS, "netherite_scrap")
    );
    /** Parts of a block name that say where an ore lies, not what it is. */
    private static final Set<String> HOST_WORDS = Set.of("ore", "ores", "block", "stone", "deepslate", "nether", "netherrack", "end", "endstone",
            "blackstone", "basalt", "tuff", "granite", "diorite", "andesite");

    private static List<OreType> types = MINECRAFT_TYPES;
    private static Map<Block, OreType> ores = Map.of();
    private static Map<Block, OreColor> visible = Map.of();
    /** The color each type is drawn in now: the player's own, else the preset's. */
    private static Map<String, OreColor> current = Map.of();
    private static int revision;
    /** Set by the server thread in singleplayer. */
    private static volatile boolean outdated = true;

    private CelestiumOrePalette() {
    }

    /**
     * All blocks with the same key share one color and one switch. The block is used for the name and the picture of the type.
     * color is the default color, colorblind the color of the colorblind-safe preset; what Vision draws is {@link #colorOf}.
     */
    public record OreType(String key, OreColor color, OreColor colorblind, Block block) {
        OreType(String key, OreColor color, Block block) {
            this(key, color, COLORBLIND.getOrDefault(key, color), block);
        }

        /** The color of the chosen preset, without the player's own color. */
        public OreColor presetColor() {
            return CelestiumClientOptions.oreColorPreset() == CelestiumClientOptions.OreColorPreset.COLORBLIND ? colorblind : color;
        }
    }

    /** The tags arrive with every world and server, and change with /reload. */
    public static void initialize() {
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> outdated = true);
    }

    /** The color of an ore, also when its type is switched off. */
    public static OreColor getColor(Block block) {
        update();
        OreType type = ores.get(block);
        return type == null ? null : current.get(type.key());
    }

    /** The color that Vision, the vein preview and the ore counter use for this type now. */
    public static OreColor colorOf(OreType type) {
        update();
        OreColor color = current.get(type.key());
        return color == null ? type.presetColor() : color;
    }

    /** The color of an ore that Vision shows now. */
    public static OreColor getVisibleColor(Block block) {
        update();
        return visible.get(block);
    }

    /** Minecraft's ores first, then those of other mods by name. */
    public static List<OreType> types() {
        update();
        return types;
    }

    /** Changes when Vision has to look at all blocks again. */
    public static int revision() {
        update();
        return revision;
    }

    /** Call after a change of the hidden ores or of the colors. */
    public static void refreshVisible() {
        Map<String, OreColor> colors = new HashMap<>();
        Set<OreColor> taken = new java.util.HashSet<>();
        for (OreType type : types) {
            OreColor own = CelestiumClientOptions.customOreColor(type.key());
            OreColor color = own == null ? type.presetColor() : own;
            // The ore counter adds up the outlines of each color, so two types must never share one exactly. One step of blue is not visible.
            OreColor wanted = color;
            for (int step = 1; !taken.add(color); step++) {
                int blue = wanted.blue() + (step % 2 == 1 ? (step + 1) / 2 : -step / 2);
                color = new OreColor(wanted.red(), wanted.green(), Math.clamp(blue, 0, 255));
            }
            colors.put(type.key(), color);
        }
        current = colors;
        Map<Block, OreColor> shown = new HashMap<>();
        ores.forEach((block, type) -> {
            if (!CelestiumClientOptions.isOreHidden(type.key())) {
                shown.put(block, colors.get(type.key()));
            }
        });
        visible = shown;
        revision++;
    }

    private static void update() {
        if (!outdated) {
            return;
        }

        outdated = false;
        Map<String, OreType> byKey = new HashMap<>();
        MINECRAFT_TYPES.forEach(type -> byKey.put(type.key(), type));
        Map<Block, OreType> found = new HashMap<>();
        MINECRAFT_ORES.forEach((block, key) -> found.put(block, byKey.get(key)));

        Map<String, List<Block>> modded = new TreeMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (found.containsKey(block)) {
                continue;
            }
            List<String> tags = BuiltInRegistries.BLOCK.wrapAsHolder(block).tags()
                    .filter(tag -> tag.location().getNamespace().equals("c")).map(tag -> tag.location().getPath()).toList();
            String key = typeOf(BuiltInRegistries.BLOCK.getKey(block).getPath(), tags);
            if (key == null) {
                continue;
            }
            if (byKey.containsKey(key)) {
                found.put(block, byKey.get(key));
            } else {
                modded.computeIfAbsent(key, name -> new ArrayList<>()).add(block);
            }
        }

        List<OreType> all = new ArrayList<>(MINECRAFT_TYPES);
        List<OreColor> used = MINECRAFT_TYPES.stream().map(OreType::color).collect(Collectors.toCollection(ArrayList::new));
        List<OreColor> usedColorblind = MINECRAFT_TYPES.stream().map(OreType::colorblind).collect(Collectors.toCollection(ArrayList::new));
        List<int[]> hosts = modded.isEmpty() ? List.of() : OreTextureColor.readHosts();
        modded.forEach((key, blocks) -> {
            Block block = plainest(blocks);
            OreColor fromTexture = OreTextureColor.of(block, key, hosts);
            OreColor color = OreTextureColor.distinct(fromTexture, used);
            OreColor colorblind = OreTextureColor.distinct(fromTexture, usedColorblind);
            used.add(color);
            usedColorblind.add(colorblind);
            OreType type = new OreType(key, color, colorblind, block);
            all.add(type);
            blocks.forEach(ore -> found.put(ore, type));
        });
        types = List.copyOf(all);
        ores = found;
        refreshVisible();
    }

    /**
     * The type of a block, or null when it is not an ore. The tag c:ores/tin says it best. Without one the name decides,
     * so that deepslate_tin_ore and tin_ore are the same.
     */
    static String typeOf(String blockName, Collection<String> commonTags) {
        List<String> materials = commonTags.stream().filter(tag -> tag.startsWith("ores/")).map(tag -> tag.substring("ores/".length())).sorted().toList();
        for (OreType type : MINECRAFT_TYPES) {
            if (materials.contains(type.key())) {
                return type.key();
            }
        }
        if (!materials.isEmpty()) {
            return materials.getFirst();
        }
        if (!commonTags.contains("ores")) {
            return null;
        }
        String material = Arrays.stream(blockName.split("[_/]")).filter(word -> !HOST_WORDS.contains(word)).collect(Collectors.joining("_"));
        return material.isEmpty() ? blockName : material;
    }

    /** Tin Ore instead of Deepslate Tin Ore. */
    private static Block plainest(List<Block> blocks) {
        return blocks.stream().min(java.util.Comparator.<Block>comparingInt(block -> BuiltInRegistries.BLOCK.getKey(block).getPath().length())
                .thenComparing(block -> BuiltInRegistries.BLOCK.getKey(block).toString())).orElseThrow();
    }
}
