package net.inklinggamer.celestium.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.player.CelestiumTreeFellingManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The client asks which logs a click on this log would fell. Only the server knows which logs players placed. */
public record RequestCelestiumTreePreviewPayload(BlockPos pos) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RequestCelestiumTreePreviewPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "request_celestium_tree_preview"));
    public static final StreamCodec<FriendlyByteBuf, RequestCelestiumTreePreviewPayload> CODEC = StreamCodec.ofMember(
            (payload, buf) -> buf.writeBlockPos(payload.pos()),
            buf -> new RequestCelestiumTreePreviewPayload(buf.readBlockPos())
    );
    /** A client asks about 4 times per second. More often is ignored, so a broken or hostile client cannot make the server search all the time. */
    private static final int MIN_TICKS_BETWEEN = 2;
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) -> context.server().execute(() -> answer(context.player(), payload.pos())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> LAST_REQUEST.remove(handler.getPlayer().getUUID())));
    }

    private static void answer(ServerPlayer player, BlockPos pos) {
        long now = player.level().getGameTime();
        Long last = LAST_REQUEST.put(player.getUUID(), now);
        if (last != null && now - last < MIN_TICKS_BETWEEN && now >= last) {
            return;
        }
        SyncCelestiumTreePreviewPayload.send(player, pos, CelestiumTreeFellingManager.previewFor(player, pos));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
