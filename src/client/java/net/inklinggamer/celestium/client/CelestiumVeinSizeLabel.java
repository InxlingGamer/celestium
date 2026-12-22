package net.inklinggamer.celestium.client;

import net.inklinggamer.celestium.client.xray.OreColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Map;

/** The number of ores ("23") below the crosshair, in the Vision color of the ore (user, 2026-12-18), while the vein preview shows. The number is what the next click breaks. */
public final class CelestiumVeinSizeLabel {
    private CelestiumVeinSizeLabel() {
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Map<?, OreColor> blocks = CelestiumVeinPreview.blocks();
        int count = blocks.isEmpty() ? CelestiumTreePreview.blocks().size() : blocks.size();
        if (count == 0 || !CelestiumClientOptions.isVeinSizeEnabled()) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        String text = Integer.toString(count);
        // The axe and the pickaxe are never in the main hand at once, so only one of the two previews shows.
        OreColor ore = blocks.isEmpty() ? CelestiumTreePreview.GOLD : CelestiumVeinPreview.targetColor();
        int color = ore == null ? 0xFFFFFFFF : 0xFF000000 | ore.red() << 16 | ore.green() << 8 | ore.blue();
        int centerX = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2;
        // Below the crosshair (the user's pick).
        int x = centerX - font.width(text) / 2;
        int y = centerY + 10;
        graphics.text(font, text, x, y, color, true);
    }

}
