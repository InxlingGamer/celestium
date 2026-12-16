package net.inklinggamer.celestium.item;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.registry.ItemIds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.Equippable;

public class ModItems {

    // ==========================================
    // BASIC ITEMS & MATERIALS
    // ==========================================
    public static final Item CELESTIUM = registerItem("celestium", new CelestiumItem(new Item.Properties().fireResistant().component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true).setId(ItemIds.CELESTIUM)));

    public static final Item SKULK_VENOM = registerItem("skulk_venom", new SkulkVenomItem(new Item.Properties().stacksTo(1).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true).setId(ItemIds.SKULK_VENOM)) {
        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay displayComponent, Consumer<Component> textConsumer, TooltipFlag type) {
            // 1. The Subtitle
            textConsumer.accept(Component.translatable("tooltip.celestium.skulk_venom.origin").withStyle(ChatFormatting.GRAY));
            textConsumer.accept(Component.empty());
            textConsumer.accept(Component.translatable("tooltip.celestium.skulk_venom.cost").withStyle(ChatFormatting.DARK_AQUA));
        }
    });

    public static final Item WARDEN_HEART = registerItem("warden_heart", new Item(new Item.Properties().component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true).setId(ItemIds.WARDEN_HEART)));

    public static final Item CELESTIUM_UPGRADE_TEMPLATE = registerItem("celestium_upgrade_template", new Item(new Item.Properties().fireResistant().rarity(Rarity.UNCOMMON).setId(ItemIds.CELESTIUM_UPGRADE_TEMPLATE)) {

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay displayComponent, Consumer<Component> textConsumer, TooltipFlag type) {
            // 1. The Subtitle
            textConsumer.accept(Component.translatable("item.minecraft.smithing_template").withStyle(ChatFormatting.GRAY));

            // 2. A blank line to separate the title from the stats
            textConsumer.accept(Component.empty());

            // 3. The "Applies to:" section
            textConsumer.accept(Component.translatable("item.minecraft.smithing_template.applies_to").withStyle(ChatFormatting.GRAY));
            textConsumer.accept(CommonComponents.space().append(Component.translatable("tooltip.celestium.celestium_upgrade_template.applies_to").withStyle(ChatFormatting.BLUE)));

            // 4. The "Ingredients:" section
            textConsumer.accept(Component.translatable("item.minecraft.smithing_template.ingredients").withStyle(ChatFormatting.GRAY));
            textConsumer.accept(CommonComponents.space().append(Component.translatable("item.celestium.celestium").withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
    });

    // ==========================================
    // ARMOR (Using the new .armor() component)
    // ==========================================
    public static final Item CELESTIUM_HELMET = registerItem("celestium_helmet", new CelestiumHelmetItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_HELMET).humanoidArmor(ModArmorMaterials.CELESTIUM, ArmorType.HELMET).component(DataComponents.ENCHANTABLE, new Enchantable(30))));

    public static final Item CELESTIUM_CHESTPLATE = registerItem("celestium_chestplate", new CelestiumChestItem(createCelestiumChestplateSettings("celestium_chestplate")));

    public static final Item CELESTIUM_ELYTRA_CHESTPLATE = registerItem("celestium_elytra_chestplate", new CelestiumChestItem(createCelestiumElytraChestplateSettings()));

    public static final Item CELESTIUM_LEGGINGS = registerItem("celestium_leggings", new CelestiumLeggingsItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_LEGGINGS).humanoidArmor(ModArmorMaterials.CELESTIUM, ArmorType.LEGGINGS)));

    public static final Item CELESTIUM_BOOTS = registerItem("celestium_boots", new CelestiumBootsItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_BOOTS).humanoidArmor(ModArmorMaterials.CELESTIUM, ArmorType.BOOTS)));

    public static final Item CELESTIUM_HORSE_ARMOR = registerItem("celestium_horse_armor", new CelestiumHorseArmorItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_HORSE_ARMOR).horseArmor(ModArmorMaterials.CELESTIUM)));


    // ==========================================
    // WEAPONS & TOOLS (Using the new modifiers)
    // ==========================================
    public static final Item CELESTIUM_SWORD = registerItem("celestium_sword", new Item(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_SWORD).sword(ModToolMaterials.CELESTIUM, 3.0F, -1.9F)));

    public static final Item CELESTIUM_PICKAXE = registerItem("celestium_pickaxe", new CelestiumPickaxeItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_PICKAXE).pickaxe(ModToolMaterials.CELESTIUM, 1.0F, -2.8F)));

    public static final Item CELESTIUM_SPEAR = registerItem("celestium_spear", new Item(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_SPEAR).spear(ModToolMaterials.CELESTIUM, 1.05F, 1.075F, 0.5F, 3.0F, 7.5F, 6.5F, 5.1F, 10.0F, 4.6F)));

    public static final Item CELESTIUM_SHOVEL = registerItem("celestium_shovel", new CelestiumShovelItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_SHOVEL)));

    public static final Item CELESTIUM_AXE = registerItem("celestium_axe", new Item(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_AXE).axe(ModToolMaterials.CELESTIUM, 5.0F, -3.0F)));

    public static final Item CELESTIUM_HOE = registerItem("celestium_hoe", new CelestiumHoeItem(new CelestiumItemProperties().fireResistant().setId(ItemIds.CELESTIUM_HOE)));

    private static Item.Properties createCelestiumChestplateSettings(String itemName) {
        return new CelestiumItemProperties()
                .fireResistant()
                .setId(ItemIds.key(itemName))
                .humanoidArmor(ModArmorMaterials.CELESTIUM, ArmorType.CHESTPLATE)
                .component(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, false));
    }

    private static Item.Properties createCelestiumElytraChestplateSettings() {
        Item.Properties settings = createCelestiumChestplateSettings("celestium_elytra_chestplate")
                .durability(1632)
                .component(DataComponents.GLIDER, Unit.INSTANCE);

        settings.component(
                DataComponents.EQUIPPABLE,
                Equippable.builder(ArmorType.CHESTPLATE.getSlot())
                        .setEquipSound(ModArmorMaterials.CELESTIUM.equipSound())
                        .setAsset(ModArmorMaterials.CELESTIUM_ELYTRA_ASSET)
                        .build()
        );

        return settings;
    }
    private static Item registerItem(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath(Celestium.MOD_ID, name), item);
    }

    public static void registerModItems() {
        Celestium.LOGGER.info("Registering items for " + Celestium.MOD_ID);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(fabricItemGroupEntries -> {
            fabricItemGroupEntries.accept(CELESTIUM);
            fabricItemGroupEntries.accept(WARDEN_HEART);
            fabricItemGroupEntries.accept(CELESTIUM_UPGRADE_TEMPLATE);
        });

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(fabricItemGroupEntries -> {
            fabricItemGroupEntries.accept(CELESTIUM_HELMET);
            fabricItemGroupEntries.accept(CELESTIUM_CHESTPLATE);
            fabricItemGroupEntries.accept(CELESTIUM_ELYTRA_CHESTPLATE);
            fabricItemGroupEntries.accept(CELESTIUM_LEGGINGS);
            fabricItemGroupEntries.accept(CELESTIUM_BOOTS);
            fabricItemGroupEntries.accept(CELESTIUM_SWORD);
            fabricItemGroupEntries.accept(CELESTIUM_SPEAR);
            fabricItemGroupEntries.accept(CELESTIUM_HORSE_ARMOR);
        });

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(fabricItemGroupEntries -> {
            fabricItemGroupEntries.accept(CELESTIUM_PICKAXE);
            fabricItemGroupEntries.accept(CELESTIUM_AXE);
            fabricItemGroupEntries.accept(CELESTIUM_SHOVEL);
            fabricItemGroupEntries.accept(CELESTIUM_HOE);
        });

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(fabricItemGroupEntries -> {
            fabricItemGroupEntries.accept(SKULK_VENOM);
        });
    }
}
