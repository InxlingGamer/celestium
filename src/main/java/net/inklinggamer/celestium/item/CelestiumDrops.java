package net.inklinggamer.celestium.item;

import net.inklinggamer.celestium.Celestium;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class CelestiumDrops {
    private CelestiumDrops() {
    }

    public static boolean isCelestiumItem(ItemStack stack) {
        return Celestium.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }
}
