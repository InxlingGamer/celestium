package net.inklinggamer.celestium.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public record SyncCelestiumSlamCooldownPayload(int remainingTicks) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncCelestiumSlamCooldownPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_slam_cooldown"));
    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumSlamCooldownPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            SyncCelestiumSlamCooldownPayload::remainingTicks,
            SyncCelestiumSlamCooldownPayload::new
    );

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ID, CODEC);
    }

    public static void send(ServerPlayer player, int remainingTicks) {
        if (remainingTicks > 0 && ServerPlayNetworking.canSend(player, ID)) {
            ServerPlayNetworking.send(player, new SyncCelestiumSlamCooldownPayload(remainingTicks));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
