package net.inklinggamer.celestium.network;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.player.CelestiumStatistics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Celestium's statistics of the player, sent right before the game's own when the Statistics screen asks for them. */
public record SyncCelestiumStatisticsPayload(Map<String, Integer> counts) implements CustomPacketPayload {
    private static final int MAX_ENTRIES = 64;
    public static final CustomPacketPayload.Type<SyncCelestiumStatisticsPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_statistics"));
    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumStatisticsPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.counts().size());
                payload.counts().forEach((key, value) -> {
                    buffer.writeUtf(key, 64);
                    buffer.writeVarInt(value);
                });
            },
            buffer -> {
                int size = buffer.readVarInt();
                if (size < 0 || size > MAX_ENTRIES) {
                    throw new IllegalArgumentException("Too many Celestium statistics: " + size);
                }
                Map<String, Integer> counts = new HashMap<>();
                for (int i = 0; i < size; i++) {
                    counts.put(buffer.readUtf(64), buffer.readVarInt());
                }
                return new SyncCelestiumStatisticsPayload(Map.copyOf(counts));
            });

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ID, CODEC);
    }

    public static void send(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, ID)) {
            ServerPlayNetworking.send(player, new SyncCelestiumStatisticsPayload(CelestiumStatistics.counts(player)));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
