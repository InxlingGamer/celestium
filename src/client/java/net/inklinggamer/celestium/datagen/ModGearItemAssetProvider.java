package net.inklinggamer.celestium.datagen;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * [1.3] The flat gear items, each with a dimmed model while it is dormant (break protection). Written as plain JSON,
 * because Minecraft's model helpers differ between the versions this mod supports. Dormant is Minecraft's own
 * {@code minecraft:broken} condition (one durability point left), the same rule the mod uses (CelestiumGear). The
 * dimmed textures come from the normal ones (celestium-audit/evidence/tests/1.3/dormanttex.js). The spear, which also
 * has a model in the hand, is in {@link ModHeldItemAssetProvider}.
 */
public class ModGearItemAssetProvider implements DataProvider {
    private static final String WORN = "minecraft:item/generated";
    private static final String HELD = "minecraft:item/handheld";
    private static final List<String[]> GEAR = List.of(
            new String[]{"celestium_helmet", WORN},
            new String[]{"celestium_chestplate", WORN},
            new String[]{"celestium_elytra_chestplate", WORN},
            new String[]{"celestium_leggings", WORN},
            new String[]{"celestium_boots", WORN},
            new String[]{"celestium_sword", HELD},
            new String[]{"celestium_pickaxe", HELD},
            new String[]{"celestium_axe", HELD},
            new String[]{"celestium_shovel", HELD},
            new String[]{"celestium_hoe", HELD}
    );

    private final FabricPackOutput output;

    public ModGearItemAssetProvider(FabricPackOutput output) {
        this.output = output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput writer) {
        List<CompletableFuture<?>> futures = new ArrayList<>();
        for (String[] gear : GEAR) {
            String name = gear[0];
            String dormant = name + "_dormant";
            futures.add(DataProvider.saveStable(writer, model(gear[1], id(name)), modelPath(name)));
            futures.add(DataProvider.saveStable(writer, model(gear[1], id(dormant)), modelPath(dormant)));
            JsonObject root = new JsonObject();
            root.add("model", whenDormant(plain(id(dormant)), plain(id(name))));
            futures.add(DataProvider.saveStable(writer, root, itemPath(name)));
        }
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "Celestium Gear Item Assets";
    }

    static JsonObject whenDormant(JsonObject dormant, JsonObject normal) {
        JsonObject condition = new JsonObject();
        condition.addProperty("type", "minecraft:condition");
        condition.addProperty("property", "minecraft:broken");
        condition.add("on_true", dormant);
        condition.add("on_false", normal);
        return condition;
    }

    private static JsonObject plain(String model) {
        JsonObject root = new JsonObject();
        root.addProperty("type", "minecraft:model");
        root.addProperty("model", model);
        return root;
    }

    private static JsonObject model(String parent, String texture) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", parent);
        textures.addProperty("layer0", texture);
        root.add("textures", textures);
        return root;
    }

    private static String id(String name) {
        return Celestium.MOD_ID + ":item/" + name;
    }

    private Path modelPath(String name) {
        return output.getOutputFolder().resolve("assets").resolve(Celestium.MOD_ID).resolve("models").resolve("item").resolve(name + ".json");
    }

    private Path itemPath(String name) {
        return output.getOutputFolder().resolve("assets").resolve(Celestium.MOD_ID).resolve("items").resolve(name + ".json");
    }
}
