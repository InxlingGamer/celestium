package net.inklinggamer.celestium.client.xray;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Ores as other mods add them. Their tags are in data/c/tags/block. */
public final class TestOres implements ModInitializer {
    @Override
    public void onInitialize() {
        for (String name : new String[] {"tin_ore", "deepslate_tin_ore", "ruby_ore", "nether_sulfur_ore", "nickel_iron_ore", "untagged_ore"}) {
            ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("celestium_vision_test", name));
            Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of().strength(3.0F).setId(key)));
        }
    }
}
