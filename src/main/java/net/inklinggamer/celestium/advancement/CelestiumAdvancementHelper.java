package net.inklinggamer.celestium.advancement;

import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class CelestiumAdvancementHelper {
    public static final String CELESTIUM_HELMET_ID = Celestium.MOD_ID + ":celestium_helmet";
    public static final String CELESTIUM_CHESTPLATE_ID = Celestium.MOD_ID + ":celestium_chestplate";
    public static final String CELESTIUM_ELYTRA_CHESTPLATE_ID = Celestium.MOD_ID + ":celestium_elytra_chestplate";
    public static final String CELESTIUM_LEGGINGS_ID = Celestium.MOD_ID + ":celestium_leggings";
    public static final String CELESTIUM_BOOTS_ID = Celestium.MOD_ID + ":celestium_boots";

    private CelestiumAdvancementHelper() {
    }

    public static boolean isFullyAscended(Player player) {
        return isFullyAscended(
                player.getItemBySlot(EquipmentSlot.HEAD),
                player.getItemBySlot(EquipmentSlot.CHEST),
                player.getItemBySlot(EquipmentSlot.LEGS),
                player.getItemBySlot(EquipmentSlot.FEET)
        );
    }

    public static boolean isFullyAscended(ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet) {
        // Compares the items themselves: this runs for every visible player in every frame.
        return head.is(ModItems.CELESTIUM_HELMET)
                && (chest.is(ModItems.CELESTIUM_CHESTPLATE) || chest.is(ModItems.CELESTIUM_ELYTRA_CHESTPLATE))
                && legs.is(ModItems.CELESTIUM_LEGGINGS)
                && feet.is(ModItems.CELESTIUM_BOOTS);
    }

    public static boolean isFullyAscended(String headItemId, String chestItemId, String legsItemId, String feetItemId) {
        return CELESTIUM_HELMET_ID.equals(headItemId)
                && isCelestiumChestItem(chestItemId)
                && CELESTIUM_LEGGINGS_ID.equals(legsItemId)
                && CELESTIUM_BOOTS_ID.equals(feetItemId);
    }

    public static boolean isCelestiumChestItem(String itemId) {
        return CELESTIUM_CHESTPLATE_ID.equals(itemId) || CELESTIUM_ELYTRA_CHESTPLATE_ID.equals(itemId);
    }
}
