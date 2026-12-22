package net.inklinggamer.celestium.item;

import java.util.ArrayList;
import java.util.List;
import net.inklinggamer.celestium.util.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class CelestiumHoeHelper {
    public static final int EFFICIENCY_LEVEL = 10;
    public static final int UNBREAKING_LEVEL = 5;
    public static final int FORTUNE_LEVEL = 5;

    private CelestiumHoeHelper() {
    }

    public static boolean isCelestiumHoe(ItemStack stack) {
        return stack.is(ModItems.CELESTIUM_HOE);
    }

    public static boolean isActiveHoe(ItemStack stack) {
        return CelestiumGear.isActive(stack, ModItems.CELESTIUM_HOE);
    }

    public static void initializeSmithingResult(ItemStack stack, RegistryAccess registryManager) {
        if (!isCelestiumHoe(stack)) {
            return;
        }

        Registry<Enchantment> enchantmentRegistry = registryManager.lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> efficiency = celestium$getEnchantment(enchantmentRegistry, Enchantments.EFFICIENCY);
        Holder<Enchantment> unbreaking = celestium$getEnchantment(enchantmentRegistry, Enchantments.UNBREAKING);
        Holder<Enchantment> fortune = celestium$getEnchantment(enchantmentRegistry, Enchantments.FORTUNE);

        EnchantmentHelper.updateEnchantments(stack, builder -> {
            builder.set(efficiency, EFFICIENCY_LEVEL);
            builder.set(unbreaking, UNBREAKING_LEVEL);
            builder.set(fortune, FORTUNE_LEVEL);
        });
    }

    public enum CropStage {
        IGNORED, GROWING, RIPE, RIPE_AND_GROWING;

        public boolean ripe() {
            return this == RIPE || this == RIPE_AND_GROWING;
        }

        public boolean growing() {
            return this == GROWING || this == RIPE_AND_GROWING;
        }
    }

    public static CropStage ageStage(int age, int maxAge) {
        return age >= maxAge ? CropStage.RIPE : CropStage.GROWING;
    }

    public static CropStage berryStage(int age) {
        return age == 2 ? CropStage.RIPE_AND_GROWING : ageStage(age, 3);
    }

    public static CropStage pitcherStage(int age, DoubleBlockHalf half) {
        return half == DoubleBlockHalf.LOWER ? ageStage(age, 4) : CropStage.IGNORED;
    }

    private static CropStage cropStage(BlockState state) {
        if (!state.is(ModTags.Blocks.CELESTIUM_HOE_SUPPORTED_CROPS)) {
            return CropStage.IGNORED;
        }
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state) ? CropStage.RIPE : CropStage.GROWING;
        }
        if (state.is(Blocks.NETHER_WART)) {
            return ageStage(state.getValue(NetherWartBlock.AGE), 3);
        }
        if (state.is(Blocks.COCOA)) {
            return ageStage(state.getValue(CocoaBlock.AGE), 2);
        }
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            return berryStage(state.getValue(SweetBerryBushBlock.AGE));
        }
        if (state.is(Blocks.PITCHER_CROP)) {
            return pitcherStage(state.getValue(PitcherCropBlock.AGE), state.getValue(PitcherCropBlock.HALF));
        }
        if (state.is(Blocks.MELON_STEM) || state.is(Blocks.PUMPKIN_STEM)) {
            return CropStage.GROWING;
        }
        if (state.is(Blocks.TORCHFLOWER) || !state.isRandomlyTicking()) {
            return CropStage.IGNORED;
        }
        // Unknown plants may grow, but we don't know how to replant them.
        if (state.getBlock().getStateDefinition().getProperty("age") instanceof IntegerProperty age) {
            return genericStage(state.getValue(age), age.getPossibleValues().getLast());
        }
        return CropStage.GROWING;
    }

    public static CropStage genericStage(int age, int maxAge) {
        return age < maxAge ? CropStage.GROWING : CropStage.IGNORED;
    }

    public static boolean isGrowthBoostedCrop(BlockState state) {
        return cropStage(state).growing();
    }

    public static boolean isRipe(BlockGetter level, BlockPos pos, BlockState state) {
        // Only flowers on farmland count as the final crop stage.
        if (state.is(Blocks.TORCHFLOWER)) {
            return state.is(ModTags.Blocks.CELESTIUM_HOE_SUPPORTED_CROPS) && level.getBlockState(pos.below()).is(Blocks.FARMLAND);
        }
        return cropStage(state).ripe();
    }

    public static boolean isUpperPitcher(BlockState state) {
        return state.is(Blocks.PITCHER_CROP) && state.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    public static BlockPos harvestCenter(BlockPos clicked, boolean upperPitcher) {
        return upperPitcher ? clicked.below() : clicked;
    }

    public static boolean canHarvest(BlockGetter level, BlockPos clicked) {
        BlockState state = level.getBlockState(clicked);
        if (!isUpperPitcher(state)) {
            return isRipe(level, clicked, state);
        }
        BlockState lower = level.getBlockState(clicked.below());
        return lower.is(Blocks.PITCHER_CROP) && cropStage(lower).ripe();
    }

    public static List<BlockPos> getHarvestTargets(BlockGetter level, BlockPos clicked) {
        if (!canHarvest(level, clicked)) {
            return List.of();
        }

        BlockPos center = harvestCenter(clicked, isUpperPitcher(level.getBlockState(clicked)));
        List<BlockPos> positions = new ArrayList<>(9);
        for (BlockPos pos : getHorizontalArea(center)) {
            if (isRipe(level, pos, level.getBlockState(pos))) {
                positions.add(pos.immutable());
            }
        }
        return positions;
    }

    public static List<BlockPos> getHorizontalArea(BlockPos center) {
        List<BlockPos> positions = new ArrayList<>(9);
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                positions.add(center.offset(offsetX, 0, offsetZ));
            }
        }
        return positions;
    }

    public static BlockState getReplantState(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.getStateForAge(0);
        }
        if (state.is(Blocks.NETHER_WART)) {
            return state.setValue(NetherWartBlock.AGE, 0);
        }
        if (state.is(Blocks.COCOA)) {
            return state.setValue(CocoaBlock.AGE, 0);
        }
        if (state.is(Blocks.PITCHER_CROP)) {
            return state.setValue(PitcherCropBlock.AGE, 0);
        }
        if (state.is(Blocks.TORCHFLOWER)) {
            return Blocks.TORCHFLOWER_CROP.defaultBlockState();
        }
        return Blocks.AIR.defaultBlockState();
    }

    private static Holder<Enchantment> celestium$getEnchantment(Registry<Enchantment> registry, net.minecraft.resources.ResourceKey<Enchantment> key) {
        Enchantment enchantment = registry.getValueOrThrow(key);
        return registry.wrapAsHolder(enchantment);
    }
}
