package net.inklinggamer.celestium.item;

import net.inklinggamer.celestium.ProjectFiles;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class CelestiumNameStyleTest {
    public static void main(String[] args) throws Exception {
        for (String path : new String[]{"celestium", "celestium_helmet", "celestium_chestplate", "celestium_elytra_chestplate",
                "celestium_leggings", "celestium_boots", "celestium_sword", "celestium_pickaxe", "celestium_axe",
                "celestium_shovel", "celestium_hoe", "celestium_spear", "celestium_horse_armor", "celestium_block"}) {
            for (boolean custom : new boolean[]{false, true}) {
                Component original = Component.literal("Name").withStyle(ChatFormatting.RED)
                        .append(Component.literal(" child").withStyle(ChatFormatting.BLUE));
                Component styled = CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("celestium", path), original, custom);
                check(styled.getString().equals("Name child"), "text preserved: " + path);
                check(styled.getStyle().getColor().getValue() == 0xFF55FF, "purple: " + path);
                check(styled.getSiblings().getFirst().getStyle().getColor().getValue() == 0xFF55FF, "child color");
                check(original.getStyle().getColor().getValue() == 0xFF5555, "source unchanged");
            }
        }
        for (String path : new String[]{"warden_heart", "skulk_venom"}) {
            check(style(path, "Custom", true).getStyle().getColor().getValue() == 0x55FFFF, "aqua");
        }
        check(style("celestium_upgrade_template", "Custom", true).getStyle().getColor().getValue() == 0xFFFF55, "template custom yellow");
        check(style("celestium_sword", "§dOld §aName§r", true).getString().equals("Old Name"), "legacy codes stripped");
        check(CelestiumNameStyle.plainName("§dCelestium Pickaxe§r").equals("Celestium Pickaxe"), "reported pickaxe text cleaned");
        Component legacy = CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("shopsandtools", "celestium_pickaxe"),
                Component.literal("§dCelestium Pickaxe§r"), false);
        check(legacy.getString().equals("Celestium Pickaxe") && legacy.getStyle().getColor().getValue() == 0xFF55FF,
                "registered legacy identity retains color and clean text");
        Component original = Component.literal("§cUnchanged");
        check(CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("minecraft", "diamond_sword"), original, false) == original, "vanilla unaffected");
        check(CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("othermod", "celestium_sword"), original, true) == original, "other mod unaffected");
        check(CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("celestium", "celestium_unknown"), original, false) == original, "no prefix matching");
        for (String namespace : new String[]{"celestium", "shopsandtools"}) {
            var language = JsonParser.parseString(Files.readString(ProjectFiles.of("src/main/resources/assets", namespace, "lang/en_us.json"))).getAsJsonObject();
            language.entrySet().forEach(entry -> {
                if (entry.getKey().startsWith("item.") || entry.getKey().startsWith("block."))
                    check(!entry.getValue().getAsString().contains("§"), "clean translation: " + entry.getKey());
            });
        }
        System.out.println("Celestium name-style helper tests passed.");
    }
    private static Component style(String path, String text, boolean custom) {
        return CelestiumNameStyle.style(Identifier.fromNamespaceAndPath("celestium", path), Component.literal(text), custom);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
