package net.inklinggamer.celestium.item;

import net.minecraft.world.item.Item;

public class CelestiumShovelItem extends Item {
    public CelestiumShovelItem(Properties settings) {
        super(settings.shovel(ModToolMaterials.CELESTIUM, 1.5F, -3.0F));
    }
}
