package net.inklinggamer.celestium.mixin.client;

import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.screens.achievement.StatsScreen$GeneralStatisticsList$Entry")
public interface StatsGeneralEntryAccessor {
    @Accessor("statDisplay")
    Component celestium$statDisplay();
}
