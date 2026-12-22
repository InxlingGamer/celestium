package net.inklinggamer.celestium.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.inklinggamer.celestium.mixin.client.StatsGeneralEntryAccessor;
import net.inklinggamer.celestium.player.CelestiumStatistics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.StatFormatter;

/**
 * One Celestium row in the General tab of the Statistics screen, drawn like the game's own rows (name left, number right,
 * every second row a little darker). 26.4 draws list rows with fewer arguments: both forms are here, each version uses its own.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class CelestiumStatEntry extends ObjectSelectionList.Entry {
    private final List<?> rows;
    private final CelestiumStatistics.Stat stat;
    private final Component name;

    public CelestiumStatEntry(List<?> rows, CelestiumStatistics.Stat stat) {
        this.rows = rows;
        this.stat = stat;
        this.name = Component.translatable(nameKey(stat));
    }

    /** The game's rows and Celestium's, sorted by name like the rows of any other mod (user's pick 2026-12-19). */
    public static List withCelestiumRows(List<?> children) {
        List rows = new ArrayList(children);
        List<CelestiumStatEntry> own = new ArrayList<>();
        for (CelestiumStatistics.Stat stat : CelestiumStatisticsClient.stats()) {
            own.add(new CelestiumStatEntry(children, stat));
        }
        rows.addAll(own);
        rows.sort(Comparator.comparing(CelestiumStatEntry::nameOf));
        return rows;
    }

    private static String nameOf(Object row) {
        return row instanceof CelestiumStatEntry entry ? entry.name.getString() : ((StatsGeneralEntryAccessor) row).celestium$statDisplay().getString();
    }

    public static String nameKey(CelestiumStatistics.Stat stat) {
        return "stat.celestium." + stat.key();
    }

    public Component name() {
        return this.name;
    }

    private String value() {
        return StatFormatter.DEFAULT.format(CelestiumStatisticsClient.count(this.stat));
    }

    public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
        draw(graphics);
    }

    public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
        draw(graphics);
    }

    private void draw(GuiGraphicsExtractor graphics) {
        var font = Minecraft.getInstance().font;
        int y = this.getContentYMiddle() - 9 / 2;
        int color = this.rows.indexOf(this) % 2 == 0 ? -1 : -4539718;
        graphics.text(font, this.name, this.getContentX() + 2, y, color);
        String value = value();
        graphics.text(font, value, this.getContentRight() - font.width(value) - 4, y, color);
    }

    @Override
    public Component getNarration() {
        return Component.translatable("narrator.select", Component.empty().append(this.name).append(CommonComponents.SPACE).append(value()));
    }
}
