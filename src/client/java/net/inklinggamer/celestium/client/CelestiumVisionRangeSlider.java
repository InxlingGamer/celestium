package net.inklinggamer.celestium.client;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** How far this player's Celestium Vision looks: 1 block up to the limit of the server. All the way right follows the server. */
public final class CelestiumVisionRangeSlider extends AbstractSliderButton {
    private final int limit;

    public CelestiumVisionRangeSlider(int width) {
        this(width, CelestiumSettings.client().visionRange());
    }

    CelestiumVisionRangeSlider(int width, int limit) {
        super(0, 0, width, DEFAULT_HEIGHT, Component.empty(), position(CelestiumClientOptions.effectiveVisionRange(limit), limit));
        this.limit = limit;
        setTooltip(Tooltip.create(Component.translatable("options.celestium.vision_range.tooltip")));
        updateMessage();
    }

    private static double position(int range, int limit) {
        return limit <= 1 ? 1.0D : (range - 1) / (double) (limit - 1);
    }

    private int range() {
        return limit <= 1 ? limit : 1 + (int) Math.round(this.value * (limit - 1));
    }

    @Override
    protected void updateMessage() {
        int range = range();
        setMessage(Component.translatable(range >= limit ? "options.celestium.vision_range.server" : "options.celestium.vision_range", range));
    }

    @Override
    protected void applyValue() {
        int range = range();
        // All the way right means "as far as the server allows", so a server with a higher limit later gives more.
        CelestiumClientOptions.setVisionRange(range >= limit ? 0 : Math.clamp(range, 1, limit));
    }
}
