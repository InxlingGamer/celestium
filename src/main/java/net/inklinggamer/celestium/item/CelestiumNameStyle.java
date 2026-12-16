package net.inklinggamer.celestium.item;

import java.util.Set;
import java.util.regex.Pattern;
import net.inklinggamer.celestium.migration.LegacyContentBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Display-only naming policy: stored custom names and vanilla anvil rules stay untouched. */
public final class CelestiumNameStyle {
    private static final Set<String> PURPLE_ITEMS = Set.of(
            "celestium", "celestium_helmet", "celestium_chestplate", "celestium_elytra_chestplate",
            "celestium_leggings", "celestium_boots", "celestium_sword", "celestium_pickaxe",
            "celestium_axe", "celestium_shovel", "celestium_hoe", "celestium_spear",
            "celestium_horse_armor", "celestium_block");
    private static final Pattern LEGACY_FORMAT = Pattern.compile("(?i)§[0-9a-fk-orx]");

    private CelestiumNameStyle() {}

    public static boolean appliesTo(ItemStack stack) {
        return !stack.isEmpty() && colorFor(BuiltInRegistries.ITEM.getKey(stack.getItem())) != null;
    }

    public static String plainName(String name) {
        return LEGACY_FORMAT.matcher(name).replaceAll("").replace("§", "");
    }

    private static @Nullable ChatFormatting colorFor(Identifier itemId) {
        if (!itemId.getNamespace().equals("celestium")
                && !itemId.getNamespace().equals(LegacyContentBridge.LEGACY_MOD_ID)) return null;
        String path = itemId.getPath();
        if (PURPLE_ITEMS.contains(path)) return ChatFormatting.LIGHT_PURPLE;
        if (path.equals("warden_heart") || path.equals("skulk_venom")) return ChatFormatting.AQUA;
        if (path.equals("celestium_upgrade_template")) return ChatFormatting.YELLOW;
        return null;
    }

    public static Component style(Identifier itemId, Component name, boolean customName) {
        ChatFormatting color = colorFor(itemId);
        if (color == null) return name;
        String path = itemId.getPath();

        if (!customName && path.equals("celestium_upgrade_template")
                && name.getContents() instanceof TranslatableContents translation
                && translation.getKey().equals("item." + itemId.getNamespace() + ".celestium_upgrade_template")) {
            return Component.translatable("item.celestium.celestium_upgrade_template.colored",
                    Component.translatable("item.celestium.celestium_upgrade_template.material").withStyle(ChatFormatting.LIGHT_PURPLE),
                    Component.translatable("item.celestium.celestium_upgrade_template.upgrade").withStyle(ChatFormatting.YELLOW));
        }
        return recolor(name, color);
    }

    private static MutableComponent recolor(Component name, ChatFormatting color) {
        // Old saves may contain literal section codes. Flatten only those names; otherwise retain translations.
        if (name.getString().indexOf('§') >= 0) {
            return Component.literal(plainName(name.getString()))
                    .setStyle(name.getStyle().withColor(color));
        }
        MutableComponent copy = name.copy().setStyle(name.getStyle().withColor(color));
        copy.getSiblings().clear();
        for (Component sibling : name.getSiblings()) copy.append(recolor(sibling, color));
        return copy;
    }
}
