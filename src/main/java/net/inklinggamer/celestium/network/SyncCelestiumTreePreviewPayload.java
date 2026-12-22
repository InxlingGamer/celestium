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

import java.util.ArrayList;
import java.util.List;

/** The logs that a click on the asked log fells, or none. Sent as small steps from that log, so 128 logs take about 400 bytes. */
public record SyncCelestiumTreePreviewPayload(BlockPos pos, List<BlockPos> blocks) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncCelestiumTreePreviewPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_tree_preview"));
    /** More than any tree can have (128), so a client never builds a huge list from a wrong packet. */
    private static final int MAX_BLOCKS = 1024;
    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumTreePreviewPayload> CODEC = StreamCodec.ofMember(
            SyncCelestiumTreePreviewPayload::write,
            SyncCelestiumTreePreviewPayload::read
    );

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ID, CODEC);
    }

    public static void send(ServerPlayer player, BlockPos pos, List<BlockPos> blocks) {
        if (ServerPlayNetworking.canSend(player, ID)) {
            ServerPlayNetworking.send(player, new SyncCelestiumTreePreviewPayload(pos, blocks));
        }
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(this.pos);
        // Every felled log is at most 127 steps away from the clicked one, so each offset fits in a byte.
        List<BlockPos> near = this.blocks.stream().filter(block -> fits(block.getX() - this.pos.getX())
                && fits(block.getY() - this.pos.getY()) && fits(block.getZ() - this.pos.getZ())).toList();
        buf.writeVarInt(near.size());
        for (BlockPos block : near) {
            buf.writeByte(block.getX() - this.pos.getX());
            buf.writeByte(block.getY() - this.pos.getY());
            buf.writeByte(block.getZ() - this.pos.getZ());
        }
    }

    private static SyncCelestiumTreePreviewPayload read(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_BLOCKS) {
            throw new IllegalArgumentException("Tree preview with " + count + " blocks");
        }
        List<BlockPos> blocks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            blocks.add(pos.offset(buf.readByte(), buf.readByte(), buf.readByte()));
        }
        return new SyncCelestiumTreePreviewPayload(pos, List.copyOf(blocks));
    }

    private static boolean fits(int offset) {
        return offset >= Byte.MIN_VALUE && offset <= Byte.MAX_VALUE;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
