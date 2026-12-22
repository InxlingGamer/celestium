package net.inklinggamer.celestium.item;

import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;

/** The number of levels from which an anvil says "Too Expensive!". Celestium items never have a limit. */
public final class CelestiumAnvilLimit {
    private CelestiumAnvilLimit() {
    }

    public static int get(CelestiumSettings settings, AnvilMenu menu, int vanillaLimit) {
        return settings.anvilsWithoutLimit() || isCelestium(menu.getSlot(0).getItem()) || isCelestium(menu.getSlot(1).getItem())
                ? Integer.MAX_VALUE
                : vanillaLimit;
    }

    private static boolean isCelestium(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(Celestium.MOD_ID);
    }
}
