package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayer player;

    // After vanilla's thread check: before it, this would run on the network thread.
    @Inject(
            method = "handlePlayerAbilities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void celestium$handleCelestiumDoubleJump(ServerboundPlayerAbilitiesPacket packet, CallbackInfo ci) {
        if (CelestiumLeggingsManager.handleFlightToggle(this.player, packet)) {
            ci.cancel();
        }
    }
}
