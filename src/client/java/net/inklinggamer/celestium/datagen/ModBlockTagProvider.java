package net.inklinggamer.celestium.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.inklinggamer.celestium.block.ModBlocks;
import net.inklinggamer.celestium.util.ModTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.concurrent.CompletableFuture;

public class ModBlockTagProvider extends FabricTagsProvider.BlockTagsProvider {
    public ModBlockTagProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registriesFuture) {
        super(output, registriesFuture);
    }

    @Override
    protected void addTags(HolderLookup.Provider wrapperLookup) {
        builder(BlockTags.MINEABLE_WITH_PICKAXE)
                .add(blockKey(ModBlocks.CELESTIUM_BLOCK));

        // Both tags are needed: the first rules out everything below diamond, the second diamond itself.
        builder(BlockTags.NEEDS_DIAMOND_TOOL)
                .add(blockKey(ModBlocks.CELESTIUM_BLOCK));

        // Empty, because Celestium tools can mine everything. Minecraft 26.4 does not start when the tag is missing.
        builder(ModTags.Blocks.INCORRECT_FOR_CELESTIUM_TOOL);

        builder(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)
                .add(blockKey(ModBlocks.CELESTIUM_BLOCK));

        addEarthBlocks(ModTags.Blocks.CELESTIUM_SHOVEL_AREA_MINEABLE);
        addEarthBlocks(ModTags.Blocks.SHOVEL_BONUS_DROPS);

        builder(ModTags.Blocks.TREE_TRUNKS)
                .forceAddTag(BlockTags.LOGS)
                .add(blockKey(Blocks.MUSHROOM_STEM));

        builder(ModTags.Blocks.TREE_CROWNS)
                .forceAddTag(BlockTags.LEAVES)
                .forceAddTag(BlockTags.WART_BLOCKS)
                .add(blockKey(Blocks.SHROOMLIGHT))
                .add(blockKey(Blocks.RED_MUSHROOM_BLOCK))
                .add(blockKey(Blocks.BROWN_MUSHROOM_BLOCK));

        builder(ModTags.Blocks.CELESTIUM_HOE_SUPPORTED_CROPS)
                .add(blockKey(Blocks.WHEAT))
                .add(blockKey(Blocks.CARROTS))
                .add(blockKey(Blocks.POTATOES))
                .add(blockKey(Blocks.BEETROOTS))
                .add(blockKey(Blocks.NETHER_WART))
                .add(blockKey(Blocks.TORCHFLOWER_CROP))
                .add(blockKey(Blocks.TORCHFLOWER))
                .add(blockKey(Blocks.PITCHER_CROP))
                .add(blockKey(Blocks.COCOA))
                .add(blockKey(Blocks.SWEET_BERRY_BUSH))
                .add(blockKey(Blocks.MELON_STEM))
                .add(blockKey(Blocks.PUMPKIN_STEM))
                .forceAddTag(BlockTags.CROPS);
    }

    private void addEarthBlocks(TagKey<Block> tag) {
        builder(tag)
                .add(blockKey(Blocks.DIRT))
                .add(blockKey(Blocks.GRASS_BLOCK))
                .add(blockKey(Blocks.COARSE_DIRT))
                .add(blockKey(Blocks.PODZOL))
                .add(blockKey(Blocks.ROOTED_DIRT))
                .add(blockKey(Blocks.MYCELIUM))
                .add(blockKey(Blocks.DIRT_PATH))
                .add(blockKey(Blocks.MUD))
                .add(blockKey(Blocks.CLAY))
                .add(blockKey(Blocks.SAND))
                .add(blockKey(Blocks.RED_SAND))
                .add(blockKey(Blocks.GRAVEL))
                .add(blockKey(Blocks.SOUL_SAND))
                .add(blockKey(Blocks.SOUL_SOIL));
    }

    private static ResourceKey<Block> blockKey(Block block) {
        return BuiltInRegistries.BLOCK.getResourceKey(block).orElseThrow();
    }
}
