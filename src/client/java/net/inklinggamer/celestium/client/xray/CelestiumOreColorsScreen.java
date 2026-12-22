package net.inklinggamer.celestium.client.xray;

import java.util.ArrayList;
import java.util.List;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.AtlasSprite;

/** The color of every type of ore that Celestium Vision shows, with the preset they start from. */
public final class CelestiumOreColorsScreen extends OptionsSubScreen {
    public CelestiumOreColorsScreen(Screen lastScreen) {
        super(lastScreen, Minecraft.getInstance().options, Component.translatable("screen.celestium.ore_colors"));
    }

    @Override
    protected void addOptions() {
        this.list.addSmall(presetButton(this::rebuildWidgets), resetButton(this::rebuildWidgets));
        List<AbstractWidget> buttons = new ArrayList<>();
        for (CelestiumOrePalette.OreType type : CelestiumOrePalette.types()) {
            buttons.add(colorButton(this, type));
        }
        this.list.addSmall(buttons);
    }

    public static CycleButton<CelestiumClientOptions.OreColorPreset> presetButton(Runnable rebuild) {
        return CycleButton.<CelestiumClientOptions.OreColorPreset>builder(
                        preset -> Component.translatable("options.celestium.ore_color_preset." + preset.name().toLowerCase(java.util.Locale.ROOT)),
                        CelestiumClientOptions::oreColorPreset)
                .withValues(CelestiumClientOptions.OreColorPreset.values())
                .withTooltip(preset -> Tooltip.create(Component.translatable("options.celestium.ore_color_preset.tooltip")))
                .create(Component.translatable("options.celestium.ore_color_preset"), (button, preset) -> {
                    CelestiumClientOptions.setOreColorPreset(preset);
                    rebuild.run();
                });
    }

    public static Button resetButton(Runnable rebuild) {
        return Button.builder(Component.translatable("screen.celestium.ore_colors.reset_all"), button -> {
            CelestiumClientOptions.resetOreColors();
            rebuild.run();
        }).tooltip(Tooltip.create(Component.translatable("screen.celestium.ore_colors.reset_all.tooltip"))).width(150).build();
    }

    /** The picture, a square in the color and the name; opens the color of that ore. An own color is marked with a star. */
    public static Button colorButton(Screen screen, CelestiumOrePalette.OreType type) {
        OreColor color = CelestiumOrePalette.colorOf(type);
        boolean own = CelestiumClientOptions.customOreColor(type.key()) != null;
        Component label = Component.empty()
                .append(Component.object(new AtlasSprite(AtlasSprite.DEFAULT_ATLAS, OreTextureColor.texture(type.block())), Component.empty()))
                .append(Component.literal(" ■ ").withColor(CelestiumClientOptions.toRgb(color)))
                .append(type.block().getName().copy())
                .append(own ? Component.literal(" *") : Component.empty());
        return Button.builder(label, button -> net.inklinggamer.celestium.client.CelestiumSettingsScreen.show(new CelestiumOreColorScreen(screen, type)))
                .tooltip(Tooltip.create(Component.translatable(own ? "screen.celestium.ore_colors.own" : "screen.celestium.ore_colors.change")))
                .width(150).build();
    }
}
