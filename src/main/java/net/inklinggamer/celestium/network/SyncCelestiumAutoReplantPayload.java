package net.inklinggamer.celestium.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.player.CelestiumTreeFellingManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A player's own choice in the Celestium settings: plant a sapling where a felled tree stood. Sent on joining and on every change. */
public record SyncCelestiumAutoReplantPayload(boolean enabled) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncCelestiumAutoReplantPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_auto_replant"));
    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumAutoReplantPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            SyncCelestiumAutoReplantPayload::enabled,
            SyncCelestiumAutoReplantPayload::new
    );

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) ->
                context.server().execute(() -> CelestiumTreeFellingManager.setAutoReplant(context.player(), payload.enabled())));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
