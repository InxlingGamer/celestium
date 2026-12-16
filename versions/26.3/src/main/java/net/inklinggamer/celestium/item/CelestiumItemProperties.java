package net.inklinggamer.celestium.item;

import net.inklinggamer.celestium.Celestium;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * Since 26.4, joining a server rebuilds every item with the tags of that server and fails when one is missing, so a player
 * with Celestium could not join a server without it. The netherite tags stand in there. No Celestium item can exist on such a server.
 */
final class CelestiumItemProperties extends Item.Properties {
    @Override
    public <T> Item.Properties delayedComponent(DataComponentType<T> type, DataComponentInitializers.SingleComponentInitializer<T> initializer) {
        return super.delayedComponent(type, registries -> initializer.create(new WithFallbackTags(registries)));
    }

    private record WithFallbackTags(HolderLookup.Provider registries) implements HolderLookup.Provider {
        @Override
        public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
            return registries.listRegistryKeys();
        }

        @Override
        public <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
            return registries.lookup(key);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> HolderSet.Named<T> getOrThrow(TagKey<T> tag) {
            if (!tag.location().getNamespace().equals(Celestium.MOD_ID) || registries.lookupOrThrow(tag.registry()).get(tag).isPresent()) {
                return registries.getOrThrow(tag);
            }
            return (HolderSet.Named<T>) (tag.registry().equals(Registries.ITEM)
                    ? registries.getOrThrow(ItemTags.NETHERITE_TOOL_MATERIALS) : registries.getOrThrow(BlockTags.INCORRECT_FOR_NETHERITE_TOOL));
        }
    }
}
