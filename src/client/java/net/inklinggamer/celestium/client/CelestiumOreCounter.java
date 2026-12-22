package net.inklinggamer.celestium.client;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How many ores of each type Celestium Vision shows. The numbers come from the Vision cache: no scan of its own.
 * Ore types without any ore in range are left out. A row of ore pictures with the number on them (the user's pick),
 * or a column with the number beside them, in one of four places (client settings).
 */
public final class CelestiumOreCounter {
    private static final int MARGIN = 4;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    /** One ore picture with a little space. */
    private static final int CELL = 20;
    private static final int COLUMN_ROW_HEIGHT = 17;
    /** A row of the game's status effect icons in the top right corner. */
    private static final int EFFECT_ROW_HEIGHT = 26;

    public enum Layout { ROW, COLUMN }

    public enum Position { TOP_LEFT, TOP_RIGHT, LEFT, RIGHT }

    private CelestiumOreCounter() {
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!CelestiumClientOptions.isOreCounterEnabled() || !CelestiumXrayController.isVisionOn() || client.debugEntries.isOverlayVisible()) {
            return;
        }

        List<Row> rows = rows(CelestiumXrayController.oreCounts());
        if (rows.isEmpty()) {
            return;
        }

        Font font = client.font;
        boolean column = CelestiumClientOptions.oreCounterLayout() == Layout.COLUMN;
        Position position = CelestiumClientOptions.oreCounterPosition();
        boolean right = position == Position.TOP_RIGHT || position == Position.RIGHT;
        int cellWidth = column ? CELL + columnTextWidth(font, rows) : CELL;
        int cellHeight = column ? COLUMN_ROW_HEIGHT : CELL;
        // A long list wraps into the next row or column.
        int perLine = column
                ? Math.max(1, (graphics.guiHeight() / 2 - MARGIN) / cellHeight)
                : Math.max(1, (graphics.guiWidth() / 2 - MARGIN) / cellWidth);
        int lines = (rows.size() + perLine - 1) / perLine;
        int width = column ? lines * cellWidth : Math.min(rows.size(), perLine) * cellWidth;
        int height = column ? Math.min(rows.size(), perLine) * cellHeight : lines * cellHeight;
        int left = right ? graphics.guiWidth() - MARGIN - width : MARGIN;
        int top = switch (position) {
            case TOP_LEFT -> MARGIN;
            case TOP_RIGHT -> MARGIN + effectRows(client.player) * EFFECT_ROW_HEIGHT;
            case LEFT, RIGHT -> (graphics.guiHeight() - height) / 2;
        };

        for (int i = 0; i < rows.size(); i++) {
            int line = i / perLine;
            int place = i % perLine;
            int x = left + (column ? line * cellWidth : place * cellWidth);
            int y = top + (column ? place * cellHeight : line * cellHeight);
            Row row = rows.get(i);
            icon(graphics, row, x, y);
            if (column) {
                graphics.text(font, Integer.toString(row.count()), x + 19, y + 4, TEXT_COLOR, true);
            } else {
                // Like the number of an item stack.
                String count = shortCount(row.count());
                graphics.text(font, count, x + 17 - font.width(count), y + 9, TEXT_COLOR, true);
            }
        }
    }

    private static int columnTextWidth(Font font, List<Row> rows) {
        return rows.stream().mapToInt(row -> font.width(Integer.toString(row.count()))).max().orElse(0) + 2;
    }

    /** 0 to 2 rows of the game's own effect icons, which stand in the top right corner. */
    public static int effectRows(Player player) {
        if (player == null) {
            return 0;
        }
        boolean beneficial = false;
        boolean other = false;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (!effect.showIcon()) {
                continue;
            }
            if (effect.getEffect().value().isBeneficial()) {
                beneficial = true;
            } else {
                other = true;
            }
        }
        return other ? 2 : beneficial ? 1 : 0;
    }

    /** 999, 1.2k, 12k: fits on an ore picture. */
    public static String shortCount(int count) {
        if (count < 1000) {
            return Integer.toString(count);
        }
        if (count < 10000) {
            return String.format(Locale.ROOT, "%.1fk", count / 1000.0D).replace(".0k", "k");
        }
        return count / 1000 + "k";
    }

    /** The picture of the ore, or a square in its color when the block has no item. */
    private static void icon(GuiGraphicsExtractor graphics, Row row, int x, int y) {
        ItemStack stack = new ItemStack(row.type().block());
        if (stack.isEmpty()) {
            graphics.fill(x + 3, y + 3, x + 13, y + 13, argb(CelestiumOrePalette.colorOf(row.type())));
        } else {
            graphics.item(stack, x, y);
        }
    }

    /** In the order of the ore filter, which puts Minecraft's ores first. */
    public static List<Row> rows(Int2IntMap counts) {
        List<Row> rows = new ArrayList<>();
        if (counts.isEmpty()) {
            return rows;
        }
        for (CelestiumOrePalette.OreType type : CelestiumOrePalette.types()) {
            int count = counts.get(argb(CelestiumOrePalette.colorOf(type)));
            if (count > 0) {
                rows.add(new Row(type, count));
            }
        }
        return rows;
    }

    /** The same number as Vision keeps for each ore (VisionSectionMixin.colorAt). */
    static int argb(OreColor color) {
        return 0xFF000000 | color.red() << 16 | color.green() << 8 | color.blue();
    }

    public record Row(CelestiumOrePalette.OreType type, int count) {
    }
}
