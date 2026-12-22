package net.inklinggamer.celestium.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.player.CelestiumLeggingsManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The player pressed jump while gliding. The server checks everything itself. */
public record BoostCelestiumGlidePayload() implements CustomPacketPayload {
    public static final Type<BoostCelestiumGlidePayload> ID =
            new Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "boost_celestium_glide"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BoostCelestiumGlidePayload> CODEC =
            StreamCodec.unit(new BoostCelestiumGlidePayload());

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) ->
                context.server().execute(() -> CelestiumLeggingsManager.handleGlideBoost(context.player()))
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
