package net.inklinggamer.celestium.client;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Crops as other mods add them: both extend CropBlock with their own seed, only {@code test_crop} is in the tag minecraft:crops
 * (data/minecraft/tags/block/crops.json). The hoe must treat the first like wheat and leave the second alone.
 */
public final class TestCrops implements ModInitializer {
    public static Block testCrop;
    public static Block untaggedCrop;
    public static Item testSeeds;
    public static Item untaggedSeeds;

    @Override
    public void onInitialize() {
        testCrop = crop("test_crop", () -> testSeeds);
        untaggedCrop = crop("untagged_crop", () -> untaggedSeeds);
        testSeeds = seeds("test_seeds", testCrop);
        untaggedSeeds = seeds("untagged_seeds", untaggedCrop);
    }

    private static Block crop(String name, ItemLike seed) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("celestium_vision_test", name));
        return Registry.register(BuiltInRegistries.BLOCK, key, new CropBlock(BlockBehaviour.Properties.of().noCollision().randomTicks()
                .instabreak().setId(key)) {
            @Override
            protected ItemLike getBaseSeedId() {
                return seed;
            }
        });
    }

    private static Item seeds(String name, Block crop) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("celestium_vision_test", name));
        return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(crop, new Item.Properties().setId(key)));
    }
}
