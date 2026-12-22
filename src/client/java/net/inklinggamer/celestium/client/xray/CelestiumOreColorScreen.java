package net.inklinggamer.celestium.client.xray;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.inklinggamer.celestium.client.CelestiumClientOptions;
import net.inklinggamer.celestium.client.CelestiumSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.util.Mth;

/** The player's own color for one type of ore: hue, saturation and brightness, or a hex code. Only the color changes, not how Vision draws. */
public final class CelestiumOreColorScreen extends OptionsSubScreen {
    private final CelestiumOrePalette.OreType type;
    private float hue;
    private float saturation;
    private float brightness;
    private StringWidget preview;
    private ColorSlider hueSlider;
    private ColorSlider saturationSlider;
    private ColorSlider brightnessSlider;
    private EditBox hex;
    /** Set while the screen itself writes into the hex box, so that its responder does not answer. */
    private boolean updating;

    public CelestiumOreColorScreen(Screen lastScreen, CelestiumOrePalette.OreType type) {
        super(lastScreen, Minecraft.getInstance().options, Component.translatable("screen.celestium.ore_color", type.block().getName()));
        this.type = type;
        readColor(CelestiumOrePalette.colorOf(type));
    }

    @Override
    protected void addOptions() {
        this.preview = new StringWidget(310, 20, Component.empty(), this.font);
        CelestiumSettingsScreen.addWide(this.list, this.preview);
        this.hueSlider = new ColorSlider(this.hue, value -> this.hue = (float) value, () -> Component.translatable("screen.celestium.ore_color.hue", Math.round(this.hue * 360) % 360));
        this.saturationSlider = new ColorSlider(this.saturation, value -> this.saturation = (float) value,
                () -> Component.translatable("screen.celestium.ore_color.saturation", Math.round(this.saturation * 100)));
        this.brightnessSlider = new ColorSlider(this.brightness, value -> this.brightness = (float) value,
                () -> Component.translatable("screen.celestium.ore_color.brightness", Math.round(this.brightness * 100)));
        CelestiumSettingsScreen.addWide(this.list, this.hueSlider);
        CelestiumSettingsScreen.addWide(this.list, this.saturationSlider);
        CelestiumSettingsScreen.addWide(this.list, this.brightnessSlider);
        this.hex = new EditBox(this.font, 150, 20, Component.translatable("screen.celestium.ore_color.hex"));
        this.hex.setMaxLength(7);
        this.hex.setTooltip(Tooltip.create(Component.translatable("screen.celestium.ore_color.hex.tooltip")));
        this.hex.setResponder(this::typed);
        Button preset = Button.builder(Component.translatable("screen.celestium.ore_color.preset"), button -> {
            CelestiumClientOptions.setCustomOreColor(this.type.key(), null);
            readColor(CelestiumOrePalette.colorOf(this.type));
            refresh(true);
        }).tooltip(Tooltip.create(Component.translatable("screen.celestium.ore_color.preset.tooltip"))).width(150).build();
        this.list.addSmall(this.hex, preset);
        refresh(true);
    }

    private void typed(String text) {
        if (this.updating) {
            return;
        }
        String digits = text.startsWith("#") ? text.substring(1) : text;
        if (digits.matches("[0-9a-fA-F]{6}")) {
            int rgb = Integer.parseInt(digits, 16);
            OreColor typed = new OreColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
            readColor(typed);
            // Exactly the typed color: going through hue, saturation and brightness can move a channel by one.
            CelestiumClientOptions.setCustomOreColor(this.type.key(), typed);
            refresh(false);
        }
    }

    /** After a slider moved. */
    private void moved() {
        CelestiumClientOptions.previewCustomOreColor(this.type.key(), color());
        refresh(true);
    }

    @Override
    public void removed() {
        CelestiumClientOptions.saveOreColors();
        super.removed();
    }

    private OreColor color() {
        int rgb = Mth.hsvToRgb(Mth.positiveModulo(this.hue, 1.0F), this.saturation, this.brightness);
        return new OreColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
    }

    private void refresh(boolean writeHex) {
        OreColor shown = CelestiumOrePalette.colorOf(this.type);
        int rgb = CelestiumClientOptions.toRgb(shown);
        boolean own = CelestiumClientOptions.customOreColor(this.type.key()) != null;
        Component text = Component.empty()
                .append(Component.object(new AtlasSprite(AtlasSprite.DEFAULT_ATLAS, OreTextureColor.texture(this.type.block())), Component.empty()))
                .append(Component.literal("  ■■■■■■■■  ").withColor(rgb))
                .append(Component.translatable(own ? "screen.celestium.ore_color.own" : "screen.celestium.ore_color.from_preset"));
        // The text widget draws from its left edge; spaces put the preview in the middle of the row.
        int spaces = Math.max(0, (310 - this.font.width(text)) / 2 / Math.max(1, this.font.width(" ")));
        this.preview.setMessage(Component.literal(" ".repeat(spaces)).append(text));
        this.hueSlider.show(this.hue);
        this.saturationSlider.show(this.saturation);
        this.brightnessSlider.show(this.brightness);
        if (writeHex) {
            this.updating = true;
            this.hex.setValue(String.format(Locale.ROOT, "#%06X", rgb));
            this.updating = false;
        }
    }

    private void readColor(OreColor color) {
        float red = color.red() / 255.0F;
        float green = color.green() / 255.0F;
        float blue = color.blue() / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float range = max - Math.min(red, Math.min(green, blue));
        this.brightness = max;
        this.saturation = max == 0.0F ? 0.0F : range / max;
        if (range > 0.0F) {
            float sixth = max == red ? (green - blue) / range : max == green ? 2.0F + (blue - red) / range : 4.0F + (red - green) / range;
            this.hue = Mth.positiveModulo(sixth / 6.0F, 1.0F);
        }
        // A grey keeps the hue it had, so moving the saturation up again gives the color back.
    }

    private final class ColorSlider extends AbstractSliderButton {
        private final DoubleConsumer setter;
        private final java.util.function.Supplier<Component> label;

        ColorSlider(double value, DoubleConsumer setter, java.util.function.Supplier<Component> label) {
            super(0, 0, 310, DEFAULT_HEIGHT, Component.empty(), value);
            this.setter = setter;
            this.label = label;
        }

        void show(double value) {
            this.value = value;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(this.label.get());
        }

        @Override
        protected void applyValue() {
            this.setter.accept(this.value);
            moved();
        }
    }
}
