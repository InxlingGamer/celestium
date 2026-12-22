package net.inklinggamer.celestium.mixin.client;

import net.inklinggamer.celestium.client.CelestiumStatEntry;
import net.inklinggamer.celestium.client.CelestiumStatisticsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ObjectSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds Celestium's statistics to the General tab, sorted by name with the game's own like the rows of any other mod.
 * The list only draws and narrates its rows, so a row of another class works. Only display: if a version changes this
 * list, the rows are simply missing (require 0), the game is never affected.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.achievement.StatsScreen$GeneralStatisticsList")
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class StatsGeneralListMixin extends ObjectSelectionList {
    private StatsGeneralListMixin(Minecraft minecraft, int width, int height, int y, int itemHeight) {
        super(minecraft, width, height, y, itemHeight);
    }

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void celestium$addRows(CallbackInfo ci) {
        if (CelestiumStatisticsClient.received()) {
            this.replaceEntries(CelestiumStatEntry.withCelestiumRows(this.children()));
        }
    }
}
