package net.inklinggamer.celestium.item;

import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Break protection [1.3]. A Celestium tool, weapon or armor piece never loses its last durability point. At 1 point left
 * it is dormant: its abilities, armor and weapon stats and combat enchantments pause until it is repaired (with Celestium
 * at an anvil, with Mending, or any other way). Dormant is exactly Minecraft's own {@code broken} item model condition
 * ({@link ItemStack#nextDamageWillBreak()}), so the dimmed icon and the rules always agree.
 */
public final class CelestiumGear {
    private static volatile Set<Item> gear;

    private CelestiumGear() {
    }

    /** The Celestium items that have durability. Horse armor and the Symbiote have none and never go dormant. */
    private static Set<Item> gear() {
        Set<Item> items = gear;
        if (items == null) {
            items = Set.of(
                    ModItems.CELESTIUM_HELMET, ModItems.CELESTIUM_CHESTPLATE, ModItems.CELESTIUM_ELYTRA_CHESTPLATE,
                    ModItems.CELESTIUM_LEGGINGS, ModItems.CELESTIUM_BOOTS,
                    ModItems.CELESTIUM_SWORD, ModItems.CELESTIUM_PICKAXE, ModItems.CELESTIUM_SPEAR, ModItems.CELESTIUM_SHOVEL,
                    ModItems.CELESTIUM_AXE, ModItems.CELESTIUM_HOE);
            gear = items;
        }
        return items;
    }

    /** A Celestium tool, weapon or armor piece with durability: it cannot break. */
    public static boolean isProtected(ItemStack stack) {
        return !stack.isEmpty() && gear().contains(stack.getItem()) && stack.isDamageableItem();
    }

    /** Down to its last durability point: abilities and stats pause until it is repaired. */
    public static boolean isDormant(ItemStack stack) {
        return isProtected(stack) && stack.nextDamageWillBreak();
    }

    /** This item, and not dormant. Use this wherever an ability asks whether a Celestium item is held or worn. */
    public static boolean isActive(ItemStack stack, Item item) {
        return stack.is(item) && !isDormant(stack);
    }
}
