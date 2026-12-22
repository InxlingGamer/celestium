package net.inklinggamer.celestium.client.xray;

import java.util.ArrayList;
import java.util.List;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.inklinggamer.celestium.client.CelestiumSettingsScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.AtlasSprite;

/** One switch for each type of ore that Celestium Vision can show. */
public final class CelestiumOreFilterScreen extends OptionsSubScreen {
    private static final int HIDDEN_COLOR = 0xA0A0A0;

    private final List<CycleButton<Boolean>> switches = new ArrayList<>();

    public CelestiumOreFilterScreen(Screen lastScreen) {
        super(lastScreen, Minecraft.getInstance().options, Component.translatable("screen.celestium.ore_filter"));
    }

    @Override
    protected void addOptions() {
        List<AbstractWidget> controls = new ArrayList<>();
        controls.add(CelestiumSettingsScreen.oreCounterButton());
        if (!(this.lastScreen instanceof CelestiumSettingsScreen)) {
            controls.add(Button.builder(Component.translatable("screen.celestium.ore_filter.settings"),
                    button -> CelestiumSettingsScreen.open(this)).width(150).build());
        }
        this.list.addSmall(controls);
        CelestiumSettingsScreen.addWide(this.list, new net.inklinggamer.celestium.client.CelestiumVisionRangeSlider(310));
        this.list.addSmall(List.of(allButton("screen.celestium.ore_filter.show_all", true), allButton("screen.celestium.ore_filter.hide_all", false)));
        // The colors have their own screen (user's pick 2026-12-19), so this one stays short.
        this.list.addSmall(CelestiumOreColorsScreen.presetButton(this::rebuildWidgets), Button.builder(Component.translatable("screen.celestium.ore_filter.colors"),
                button -> CelestiumSettingsScreen.show(new CelestiumOreColorsScreen(this))).width(150).build());
        this.switches.clear();
        List<AbstractWidget> widgets = new ArrayList<>();
        for (CelestiumOrePalette.OreType type : CelestiumOrePalette.types()) {
            CycleButton<Boolean> button = CycleButton.<Boolean>builder(shown -> label(type, shown), () -> !CelestiumClientOptions.isOreHidden(type.key()))
                    .withValues(true, false)
                    .displayOnlyValue()
                    .create(type.block().getName(), (pressed, shown) -> CelestiumClientOptions.setOresHidden(List.of(type.key()), !shown));
            this.switches.add(button);
            widgets.add(button);
        }
        this.list.addSmall(widgets);
    }

    private Button allButton(String text, boolean shown) {
        return Button.builder(Component.translatable(text), button -> {
            CelestiumClientOptions.setOresHidden(CelestiumOrePalette.types().stream().map(CelestiumOrePalette.OreType::key).toList(), !shown);
            this.switches.forEach(ore -> ore.setValue(shown));
        }).width(150).build();
    }

    /** The picture of the ore, a square in the color of its outlines, the name and the state. Everything turns gray when the ore is hidden. */
    private static Component label(CelestiumOrePalette.OreType type, boolean shown) {
        OreColor color = CelestiumOrePalette.colorOf(type);
        return Component.empty()
                .append(Component.object(new AtlasSprite(AtlasSprite.DEFAULT_ATLAS, OreTextureColor.texture(type.block())), Component.empty()))
                .append(Component.literal(" \u25A0 ").withColor(shown ? color.red() << 16 | color.green() << 8 | color.blue() : HIDDEN_COLOR))
                .append(type.block().getName().withColor(shown ? 0xFFFFFF : HIDDEN_COLOR))
                .append(Component.literal(": ").withColor(shown ? 0xFFFFFF : HIDDEN_COLOR))
                .append((shown ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF).copy().withStyle(shown ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
