package net.inklinggamer.celestium.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public record SyncCelestiumSlamTargetPayload(BlockPos pos, Identifier dimensionId, int durationTicks, Identifier target) implements CustomPacketPayload {
    public static final Type<SyncCelestiumSlamTargetPayload> ID =
            new Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_slam_target"));
    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumSlamTargetPayload> CODEC = StreamCodec.ofMember(
            (payload, buf) -> {
                buf.writeBlockPos(payload.pos());
                buf.writeIdentifier(payload.dimensionId());
                buf.writeVarInt(payload.durationTicks());
                buf.writeIdentifier(payload.target());
            },
            buf -> new SyncCelestiumSlamTargetPayload(
                    buf.readBlockPos(),
                    buf.readIdentifier(),
                    buf.readVarInt(),
                    buf.readIdentifier()
            )
    );

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ID, CODEC);
    }

    public static void send(ServerPlayer player, BlockPos pos, Identifier dimensionId, int durationTicks, Identifier target) {
        if (ServerPlayNetworking.canSend(player, ID)) {
            ServerPlayNetworking.send(player, new SyncCelestiumSlamTargetPayload(pos, dimensionId, durationTicks, target));
        } else if (ServerPlayNetworking.canSend(player, SyncCelestiumTrialChamberMarkerPayload.ID)) {
            SyncCelestiumTrialChamberMarkerPayload.send(player, pos, dimensionId, durationTicks);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
