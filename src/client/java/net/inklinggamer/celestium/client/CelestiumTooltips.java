package net.inklinggamer.celestium.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.inklinggamer.celestium.item.CelestiumShovelHelper;
import net.inklinggamer.celestium.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What each item can do, its controls and its modes. Shown only while Shift is held, to keep the tooltips small. */
public final class CelestiumTooltips {
    private static final String USE = "key.use";
    private static final String ATTACK = "key.attack";
    private static final String SNEAK = "key.sneak";
    private static final String JUMP = "key.jump";
    private static final String FORWARD = "key.forward";

    /** The keys that each control line names, in the order of the line. An item without controls has no lines. */
    private static final Map<Item, List<List<String>>> CONTROLS = Map.ofEntries(
            Map.entry(ModItems.CELESTIUM_HELMET, List.of(List.of("key.celestium.celestium_xray"), List.of("key.celestium.ore_filter"))),
            Map.entry(ModItems.CELESTIUM_CHESTPLATE, List.of()),
            Map.entry(ModItems.CELESTIUM_ELYTRA_CHESTPLATE, List.of(List.of(JUMP))),
            Map.entry(ModItems.CELESTIUM_LEGGINGS, List.of(List.of(JUMP), List.of(), List.of(JUMP))),
            Map.entry(ModItems.CELESTIUM_BOOTS, List.of(List.of(SNEAK, FORWARD), List.of(SNEAK))),
            Map.entry(ModItems.CELESTIUM_HORSE_ARMOR, List.of()),
            Map.entry(ModItems.CELESTIUM_SWORD, List.of()),
            Map.entry(ModItems.CELESTIUM_AXE, List.of(List.of(SNEAK))),
            Map.entry(ModItems.CELESTIUM_SPEAR, List.of()),
            Map.entry(ModItems.CELESTIUM_PICKAXE, List.of(List.of(USE), List.of(SNEAK), List.of("key.celestium.pickaxe_enchant_mode"))),
            Map.entry(ModItems.CELESTIUM_SHOVEL, List.of(List.of(USE), List.of(JUMP, SNEAK), List.of(ATTACK))),
            Map.entry(ModItems.CELESTIUM_HOE, List.of(List.of(USE))),
            Map.entry(ModItems.SKULK_VENOM, List.of())
    );

    private CelestiumTooltips() {
    }

    public static void initialize() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            List<List<String>> controls = CONTROLS.get(stack.getItem());
            if (controls == null || lines.isEmpty()) {
                return;
            }

            // Right below the name.
            lines.addAll(1, Minecraft.getInstance().hasShiftDown() ? details(stack, controls) : List.of(
                    text("hold_shift_1", ChatFormatting.DARK_GRAY, Component.literal("Shift").withStyle(ChatFormatting.LIGHT_PURPLE)),
                    text("hold_shift_2", ChatFormatting.DARK_GRAY)));
            if (CelestiumGear.isDormant(stack)) {
                lines.add(1, text("dormant", ChatFormatting.RED));
            }
        });
    }

    private static List<Component> details(ItemStack stack, List<List<String>> controls) {
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        boolean symbiote = stack.is(ModItems.SKULK_VENOM);
        // Nothing that the server turned off.
        CelestiumSettings settings = CelestiumSettings.client();
        boolean noVision = stack.is(ModItems.CELESTIUM_HELMET) && !settings.celestiumVision();
        boolean noGrowthAura = stack.is(ModItems.CELESTIUM_HOE) && !settings.growthAura();
        // Like Vision: the first line and the controls belong to tree felling.
        boolean axe = stack.is(ModItems.CELESTIUM_AXE);
        // The shovel names its three slam targets on two lines.
        boolean shovel = stack.is(ModItems.CELESTIUM_SHOVEL);
        boolean pickaxe = stack.is(ModItems.CELESTIUM_PICKAXE);
        boolean leggings = stack.is(ModItems.CELESTIUM_LEGGINGS);
        boolean noClimb = stack.is(ModItems.CELESTIUM_BOOTS) && !settings.wallClimb();
        boolean noJump = leggings && !settings.doubleJump();
        boolean noArea = (pickaxe || shovel) && !settings.areaMining();
        boolean noVein = pickaxe && !settings.veinMining();
        boolean noFelling = axe && !settings.treeFelling();
        List<Component> lines = new ArrayList<>();
        if (symbiote) {
            lines.add(text("skulk_venom.origin", ChatFormatting.GRAY));
            if (!settings.sculkSymbiote()) {
                return lines;
            }
        }
        if (!noVision && !noFelling && !noVein) {
            String suffix = noJump ? "_no_double_jump" : noClimb ? "_no_wall_climb" : shovel && noArea ? "_no_area" : "";
            lines.add(text(item + ".ability_1" + suffix, ChatFormatting.GRAY));
        }
        if (!noGrowthAura) {
            // Only the text of the hoe uses the number.
            lines.add(text(item + (pickaxe && noArea ? ".ability_2_no_area" : ".ability_2"), ChatFormatting.GRAY, settings.growthAuraSpeed()));
        }
        if (axe || shovel) {
            lines.add(text(item + ".ability_3", ChatFormatting.GRAY));
        }
        // Keep the original line numbers when a control is hidden.
        for (int line = 0; line < controls.size(); line++) {
            if (noVision || noFelling || noClimb
                    || line == 0 && (noArea || noJump)
                    || line == 1 && noVein
                    || !settings.glideBoost() && (stack.is(ModItems.CELESTIUM_ELYTRA_CHESTPLATE) || leggings && line == 2)) {
                continue;
            }
            Object[] keys = controls.get(line).stream().map(name -> Component.keybind(name).withStyle(ChatFormatting.LIGHT_PURPLE)).toArray();
            lines.add(text(item + ".control_" + (line + 1), ChatFormatting.WHITE, keys));
        }
        if (CelestiumPickaxeHelper.isCelestiumPickaxe(stack)) {
            lines.add(text(CelestiumPickaxeHelper.isSilkModeEnabled(stack) ? "celestium_pickaxe_mode_silk_touch" : "celestium_pickaxe_mode_fortune", ChatFormatting.AQUA));
            if (settings.areaMining()) {
                lines.add(text(CelestiumPickaxeHelper.isAreaMiningEnabled(stack) ? "celestium_pickaxe_area_enabled" : "celestium_pickaxe_area_disabled", ChatFormatting.GREEN));
            }
        } else if (shovel && settings.areaMining()) {
            lines.add(text(CelestiumShovelHelper.isAreaMiningEnabled(stack) ? "celestium_shovel_area_enabled" : "celestium_shovel_area_disabled", ChatFormatting.GREEN));
        } else if (symbiote) {
            lines.add(Component.empty());
            lines.add(text("skulk_venom.cost", ChatFormatting.DARK_AQUA));
        }
        return lines;
    }

    private static Component text(String key, ChatFormatting color, Object... values) {
        return Component.translatable("tooltip.celestium." + key, values).withStyle(color);
    }
}
