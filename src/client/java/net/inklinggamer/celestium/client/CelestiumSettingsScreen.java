package net.inklinggamer.celestium.client;

import java.util.List;
import java.util.function.Consumer;
import net.inklinggamer.celestium.client.xray.CelestiumOreFilterScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

public final class CelestiumSettingsScreen extends OptionsSubScreen {
    public CelestiumSettingsScreen(Screen lastScreen) {
        super(lastScreen, Minecraft.getInstance().options, Component.translatable("screen.celestium.settings"));
    }

    public static void open(Screen parent) {
        show(new CelestiumSettingsScreen(parent));
    }

    /** Opens a screen. 26.1 does it on Minecraft itself, so its copy of this class differs here. */
    public static void show(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    /** One widget across the whole row. 26.1 has no addBig for widgets, so its copy of this class differs here. */
    public static void addWide(net.minecraft.client.gui.components.OptionsList list, net.minecraft.client.gui.components.AbstractWidget widget) {
        list.addBig(widget);
    }

    @Override
    protected void addOptions() {
        this.list.addSmall(List.of(
                toggle("options.celestium.armor_glow", CelestiumClientOptions.isArmorGlowEnabled(), CelestiumClientOptions::setArmorGlow),
                toggle("options.celestium.mode_badge", CelestiumClientOptions.isModeBadgeEnabled(), CelestiumClientOptions::setModeBadge),
                veinSizeButton(),
                toggle("options.celestium.auto_replant", CelestiumClientOptions.isAutoReplantEnabled(), CelestiumClientOptions::setAutoReplant)));
        this.list.addSmall(List.of(
                oreCounterButton(),
                choice("options.celestium.ore_counter_layout", CelestiumOreCounter.Layout.values(), CelestiumClientOptions::oreCounterLayout, CelestiumClientOptions::setOreCounterLayout),
                choice("options.celestium.ore_counter_position", CelestiumOreCounter.Position.values(), CelestiumClientOptions::oreCounterPosition, CelestiumClientOptions::setOreCounterPosition)));
        addWide(this.list, new CelestiumVisionRangeSlider(310));
        this.list.addBig(Button.builder(Component.translatable("options.celestium.ore_filter"),
                button -> this.minecraft.gui.setScreen(new CelestiumOreFilterScreen(this))).width(310).build());
    }

    public static CycleButton<Boolean> veinSizeButton() {
        return toggle("options.celestium.vein_size", CelestiumClientOptions.isVeinSizeEnabled(), CelestiumClientOptions::setVeinSize);
    }

    public static CycleButton<Boolean> oreCounterButton() {
        return toggle("options.celestium.ore_counter", CelestiumClientOptions.isOreCounterEnabled(), CelestiumClientOptions::setOreCounter);
    }

    /** A switch with more than two values. Their texts are the option key plus the value in lower case. */
    private static <E extends Enum<E>> CycleButton<E> choice(String key, E[] values, java.util.function.Supplier<E> current, Consumer<E> setter) {
        return CycleButton.<E>builder(value -> Component.translatable(key + "." + value.name().toLowerCase(java.util.Locale.ROOT)), current)
                .withValues(values)
                .withTooltip(value -> Tooltip.create(Component.translatable(key + ".tooltip")))
                .create(Component.translatable(key), (button, value) -> setter.accept(value));
    }

    private static CycleButton<Boolean> toggle(String key, boolean enabled, Consumer<Boolean> setter) {
        return CycleButton.onOffBuilder(enabled)
                .withTooltip(value -> Tooltip.create(Component.translatable(key + ".tooltip")))
                .create(Component.translatable(key), (button, value) -> setter.accept(value));
    }
}
