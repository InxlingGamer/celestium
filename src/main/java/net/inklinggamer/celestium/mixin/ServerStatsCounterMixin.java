package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.network.SyncCelestiumStatisticsPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Statistics screen asks for the statistics; Celestium's go first, so they are there when the screen builds its lists. */
@Mixin(ServerStatsCounter.class)
public abstract class ServerStatsCounterMixin {
    @Inject(method = "sendStats", at = @At("HEAD"))
    private void celestium$sendOwnStatistics(ServerPlayer player, CallbackInfo ci) {
        SyncCelestiumStatisticsPayload.send(player);
    }
}
