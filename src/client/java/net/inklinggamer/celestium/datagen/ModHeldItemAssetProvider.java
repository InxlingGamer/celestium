package net.inklinggamer.celestium.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ModHeldItemAssetProvider implements DataProvider {
    private static final List<String> INVENTORY_DISPLAY_CONTEXTS = List.of("gui", "ground", "fixed", "on_shelf");
    private static final List<InHandItemDefinition> IN_HAND_ITEMS = List.of(
            new InHandItemDefinition(
                    "celestium_spear",
                    "minecraft:item/generated",
                    Celestium.MOD_ID + ":item/celestium_spear",
                    "minecraft:item/spear_in_hand",
                    Celestium.MOD_ID + ":item/celestium_spear_in_hand",
                    1.95D
            )
    );

    /** [1.3] Suffix of the dimmed model and texture shown while the item is dormant (break protection). */
    private static final String DORMANT = "_dormant";

    private final FabricPackOutput output;

    public ModHeldItemAssetProvider(FabricPackOutput output) {
        this.output = output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput writer) {
        CompletableFuture<?>[] futures = IN_HAND_ITEMS.stream()
                .flatMap(definition -> List.of(
                        DataProvider.saveStable(writer, createSimpleModel(definition.baseModelParent(), definition.baseTexture()), getModelPath(definition.itemName())),
                        DataProvider.saveStable(writer, createSimpleModel(definition.inHandModelParent(), definition.inHandTexture()), getModelPath(definition.inHandModelName())),
                        DataProvider.saveStable(writer, createSimpleModel(definition.baseModelParent(), definition.baseTexture() + DORMANT), getModelPath(definition.itemName() + DORMANT)),
                        DataProvider.saveStable(writer, createSimpleModel(definition.inHandModelParent(), definition.inHandTexture() + DORMANT), getModelPath(definition.inHandModelName() + DORMANT)),
                        DataProvider.saveStable(writer, createDisplayContextItemAsset(definition), getItemPath(definition.itemName()))
                ).stream())
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(futures);
    }

    @Override
    public String getName() {
        return "Celestium Held Item Assets";
    }

    private JsonObject createSimpleModel(String parent, String texture) {
        JsonObject root = new JsonObject();
        JsonObject textures = new JsonObject();
        root.addProperty("parent", parent);
        textures.addProperty("layer0", texture);
        root.add("textures", textures);
        return root;
    }

    private JsonObject createDisplayContextItemAsset(InHandItemDefinition definition) {
        JsonObject root = new JsonObject();
        root.add("model", ModGearItemAssetProvider.whenDormant(createDisplayContextModel(definition, DORMANT), createDisplayContextModel(definition, "")));
        root.addProperty("swap_animation_scale", definition.swapAnimationScale());
        return root;
    }

    private JsonObject createDisplayContextModel(InHandItemDefinition definition, String suffix) {
        JsonObject model = new JsonObject();
        JsonArray cases = new JsonArray();
        JsonObject inventoryCase = new JsonObject();
        JsonObject inventoryModel = new JsonObject();
        JsonArray when = new JsonArray();
        JsonObject fallback = new JsonObject();

        inventoryModel.addProperty("type", "minecraft:model");
        inventoryModel.addProperty("model", getItemModelId(definition.itemName() + suffix));
        inventoryCase.add("model", inventoryModel);

        for (String context : INVENTORY_DISPLAY_CONTEXTS) {
            when.add(context);
        }
        inventoryCase.add("when", when);
        cases.add(inventoryCase);

        fallback.addProperty("type", "minecraft:model");
        fallback.addProperty("model", getItemModelId(definition.inHandModelName() + suffix));

        model.addProperty("type", "minecraft:select");
        model.add("cases", cases);
        model.add("fallback", fallback);
        model.addProperty("property", "minecraft:display_context");
        return model;
    }

    private String getItemModelId(String modelName) {
        return Celestium.MOD_ID + ":item/" + modelName;
    }

    private Path getModelPath(String fileName) {
        return output.getOutputFolder()
                .resolve("assets")
                .resolve(Celestium.MOD_ID)
                .resolve("models")
                .resolve("item")
                .resolve(fileName + ".json");
    }

    private Path getItemPath(String fileName) {
        return output.getOutputFolder()
                .resolve("assets")
                .resolve(Celestium.MOD_ID)
                .resolve("items")
                .resolve(fileName + ".json");
    }

    private record InHandItemDefinition(
            String itemName,
            String baseModelParent,
            String baseTexture,
            String inHandModelParent,
            String inHandTexture,
            double swapAnimationScale
    ) {
        private String inHandModelName() {
            return itemName + "_in_hand";
        }
    }
}
