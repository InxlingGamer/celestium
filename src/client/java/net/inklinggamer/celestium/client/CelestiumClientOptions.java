package net.inklinggamer.celestium.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.inklinggamer.celestium.config.CelestiumSettings;

/** Settings that change only what this player sees. Kept in config/celestium-client.properties. */
public final class CelestiumClientOptions {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("celestium-client.properties");
    private static final String ARMOR_GLOW = "armorGlow";
    private static final String HIDDEN_ORES = "hiddenOres";
    private static final String MODE_BADGE = "modeBadge";
    private static final String VEIN_SIZE = "veinSize";
    private static final String ORE_COUNTER = "oreCounter";
    private static final String AUTO_REPLANT = "autoReplant";
    private static final String ORE_COUNTER_LAYOUT = "oreCounterLayout";
    private static final String ORE_COUNTER_POSITION = "oreCounterPosition";
    private static final String ORE_COLOR_PRESET = "oreColorPreset";
    private static final String ORE_COLORS = "oreColors";
    private static final String VISION_RANGE = "visionRange";
    private static final Properties VALUES = load();
    /** The ores that are switched off, so that ores of new mods are shown. */
    private static final Set<String> HIDDEN = Arrays.stream(VALUES.getProperty(HIDDEN_ORES, "").split(","))
            .map(String::strip).filter(key -> !key.isEmpty()).collect(Collectors.toCollection(TreeSet::new));
    private static boolean armorGlow = !"false".equals(VALUES.getProperty(ARMOR_GLOW));
    private static boolean modeBadge = !"false".equals(VALUES.getProperty(MODE_BADGE));
    private static boolean veinSize = !"false".equals(VALUES.getProperty(VEIN_SIZE));
    private static boolean oreCounter = !"false".equals(VALUES.getProperty(ORE_COUNTER));
    private static boolean autoReplant = !"false".equals(VALUES.getProperty(AUTO_REPLANT));
    private static CelestiumOreCounter.Layout oreCounterLayout = read(ORE_COUNTER_LAYOUT, CelestiumOreCounter.Layout.ROW);
    private static CelestiumOreCounter.Position oreCounterPosition = read(ORE_COUNTER_POSITION, CelestiumOreCounter.Position.TOP_LEFT);
    private static OreColorPreset oreColorPreset = read(ORE_COLOR_PRESET, OreColorPreset.DEFAULT);
    /** The player's own colors per ore type, "diamond:66ffff,tin:a0b0c0". Wrong entries are left out. */
    private static final Map<String, OreColor> ORE_COLOR_MAP = readColors(VALUES.getProperty(ORE_COLORS, ""));
    private static boolean oreColorsDirty;
    /** 0 = as far as the server allows. */
    private static int visionRange = readRange(VALUES.getProperty(VISION_RANGE, "0"));

    /** Which colors Vision starts from before the player's own ones. */
    public enum OreColorPreset {
        DEFAULT, COLORBLIND
    }

    private CelestiumClientOptions() {
    }

    public static boolean isArmorGlowEnabled() {
        return armorGlow;
    }

    public static void setArmorGlow(boolean enabled) {
        armorGlow = enabled;
        save(ARMOR_GLOW, Boolean.toString(enabled));
    }

    /** The modes of the held pickaxe or shovel, next to the hotbar. */
    public static boolean isModeBadgeEnabled() {
        return modeBadge;
    }

    public static void setModeBadge(boolean enabled) {
        modeBadge = enabled;
        save(MODE_BADGE, Boolean.toString(enabled));
    }

    /** The number of ores of the vein preview or logs of the tree preview, below the crosshair. */
    public static boolean isVeinSizeEnabled() {
        return veinSize;
    }

    public static void setVeinSize(boolean enabled) {
        veinSize = enabled;
        save(VEIN_SIZE, Boolean.toString(enabled));
    }

    /** A sapling from the inventory where a tree felled with the Celestium Axe stood. The server plants it, so it is told about every change. */
    public static boolean isAutoReplantEnabled() {
        return autoReplant;
    }

    public static void setAutoReplant(boolean enabled) {
        autoReplant = enabled;
        save(AUTO_REPLANT, Boolean.toString(enabled));
        CelestiumClientNetworking.sendAutoReplant();
    }

    /** How many ores of each type Celestium Vision shows, in the top left corner. */
    public static boolean isOreCounterEnabled() {
        return oreCounter;
    }

    public static void setOreCounter(boolean enabled) {
        oreCounter = enabled;
        save(ORE_COUNTER, Boolean.toString(enabled));
    }

    /** A row (the default) or a column. */
    public static CelestiumOreCounter.Layout oreCounterLayout() {
        return oreCounterLayout;
    }

    public static void setOreCounterLayout(CelestiumOreCounter.Layout layout) {
        oreCounterLayout = layout;
        save(ORE_COUNTER_LAYOUT, layout.name().toLowerCase(Locale.ROOT));
    }

    public static CelestiumOreCounter.Position oreCounterPosition() {
        return oreCounterPosition;
    }

    public static void setOreCounterPosition(CelestiumOreCounter.Position position) {
        oreCounterPosition = position;
        save(ORE_COUNTER_POSITION, position.name().toLowerCase(Locale.ROOT));
    }

    public static OreColorPreset oreColorPreset() {
        return oreColorPreset;
    }

    public static void setOreColorPreset(OreColorPreset preset) {
        oreColorPreset = preset;
        save(ORE_COLOR_PRESET, preset.name().toLowerCase(Locale.ROOT));
        CelestiumOrePalette.refreshVisible();
    }

    /** The player's own color of a type, or null for the color of the preset. */
    public static OreColor customOreColor(String key) {
        return ORE_COLOR_MAP.get(key);
    }

    /** null goes back to the color of the preset. */
    public static void setCustomOreColor(String key, OreColor color) {
        if (previewCustomOreColor(key, color)) {
            saveOreColors();
        }
    }

    public static boolean previewCustomOreColor(String key, OreColor color) {
        if (Objects.equals(customOreColor(key), color)) {
            return false;
        }
        if (color == null) {
            ORE_COLOR_MAP.remove(key);
        } else {
            ORE_COLOR_MAP.put(key, color);
        }
        oreColorsDirty = true;
        CelestiumOrePalette.refreshVisible();
        return true;
    }

    /** Every type back to the color of the preset. */
    public static void resetOreColors() {
        ORE_COLOR_MAP.clear();
        oreColorsDirty = true;
        saveOreColors();
        CelestiumOrePalette.refreshVisible();
    }

    public static void saveOreColors() {
        if (!oreColorsDirty) {
            return;
        }
        save(ORE_COLORS, ORE_COLOR_MAP.entrySet().stream()
                .map(entry -> entry.getKey() + ":" + String.format(Locale.ROOT, "%06x", toRgb(entry.getValue()))).collect(Collectors.joining(",")));
        oreColorsDirty = false;
    }

    /** How far this player's Vision looks, 0 for the server's limit. Never more than the server allows: see {@link #effectiveVisionRange}. */
    public static int visionRange() {
        return visionRange;
    }

    public static void setVisionRange(int blocks) {
        int clamped = Math.clamp(blocks, 0, CelestiumSettings.MAX_VISION_RANGE);
        if (visionRange == clamped) {
            return;
        }
        visionRange = clamped;
        save(VISION_RANGE, Integer.toString(visionRange));
    }

    /** The player's range, but never beyond the server's. */
    public static int effectiveVisionRange(int serverLimit) {
        return visionRange <= 0 ? serverLimit : Math.min(visionRange, serverLimit);
    }

    static Map<String, OreColor> readColors(String text) {
        Map<String, OreColor> colors = new TreeMap<>();
        for (String entry : text.split(",")) {
            String[] parts = entry.strip().split(":");
            if (parts.length == 2 && !parts[0].isBlank() && parts[1].strip().matches("[0-9a-fA-F]{6}")) {
                int rgb = Integer.parseInt(parts[1].strip(), 16);
                colors.put(parts[0].strip(), new OreColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255));
            }
        }
        return colors;
    }

    private static int readRange(String text) {
        try {
            return Math.clamp(Integer.parseInt(text.strip()), 0, CelestiumSettings.MAX_VISION_RANGE);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    public static int toRgb(OreColor color) {
        return color.red() << 16 | color.green() << 8 | color.blue();
    }

    /** A value of an enum, or the default when the file has none or a wrong one. */
    private static <E extends Enum<E>> E read(String name, E fallback) {
        String value = VALUES.getProperty(name, "").strip().toUpperCase(Locale.ROOT);
        for (E constant : fallback.getDeclaringClass().getEnumConstants()) {
            if (constant.name().equals(value)) {
                return constant;
            }
        }
        return fallback;
    }

    /** Whether Celestium Vision leaves out this type of ore, see CelestiumOrePalette. */
    public static boolean isOreHidden(String key) {
        return HIDDEN.contains(key);
    }

    public static void setOresHidden(Collection<String> keys, boolean hidden) {
        if (hidden) {
            HIDDEN.addAll(keys);
        } else {
            HIDDEN.removeAll(keys);
        }
        CelestiumOrePalette.refreshVisible();
        save(HIDDEN_ORES, String.join(",", HIDDEN));
    }

    private static void save(String name, String value) {
        VALUES.setProperty(name, value);
        try (Writer writer = Files.newBufferedWriter(FILE)) {
            VALUES.store(writer, "Celestium, client settings");
        } catch (IOException exception) {
            Celestium.LOGGER.warn("Could not save {}", FILE, exception);
        }
    }

    private static Properties load() {
        Properties values = new Properties();
        if (Files.exists(FILE)) {
            try (Reader reader = Files.newBufferedReader(FILE)) {
                values.load(reader);
            } catch (IOException | IllegalArgumentException exception) {
                Celestium.LOGGER.warn("Could not read {}", FILE, exception);
            }
        }
        return values;
    }
}
