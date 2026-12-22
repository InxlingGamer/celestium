package net.inklinggamer.celestium.network;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.lang.reflect.RecordComponent;
import java.util.HashMap;
import java.util.Map;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.minecraft.network.FriendlyByteBuf;

public final class SyncCelestiumSettingsPayloadTest {
    private SyncCelestiumSettingsPayloadTest() {
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            roundTrip(buf, CelestiumSettings.DEFAULTS);
            roundTrip(buf, new CelestiumSettings(false, 5, false, false, 67, 3, 0, false, false, false,
                    false, 37, false, false, false, false, false));

            buf.writeVarInt(0);
            expect(buf, CelestiumSettings.DEFAULTS);
            buf.writeVarInt(2);
            pair(buf, "futureSetting", 999);
            pair(buf, "wallClimb", 0);
            expect(buf, new CelestiumSettings(true, 16, true, true, 50, 20, 30, true, true, true,
                    true, 128, true, true, true, false, true));

            for (int value : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE}) {
                buf.writeVarInt(1);
                pair(buf, "veinMiningLimit", value);
                check(read(buf).veinMiningLimit() == (value < 1 ? 1 : 1024));
            }

            buf.writeVarInt(64);
            for (int i = 0; i < 64; i++) {
                pair(buf, "x".repeat(64), i);
            }
            expect(buf, CelestiumSettings.DEFAULTS);
            buf.writeVarInt(65);
            for (int i = 0; i < 65; i++) {
                pair(buf, "futureSetting", i);
            }
            reject(buf);
            buf.writeVarInt(-1);
            reject(buf);
            buf.writeVarInt(1);
            pair(buf, "x".repeat(65), 0);
            reject(buf);
        } finally {
            buf.release();
        }
    }

    private static void roundTrip(FriendlyByteBuf buf, CelestiumSettings settings) throws ReflectiveOperationException {
        SyncCelestiumSettingsPayload.CODEC.encode(buf, new SyncCelestiumSettingsPayload(settings));
        buf.markReaderIndex();
        // Check each name and value independently, even when several switches have the same value.
        Map<String, Integer> pairs = new HashMap<>();
        int count = buf.readVarInt();
        for (int i = 0; i < count; i++) {
            pairs.put(buf.readUtf(64), buf.readVarInt());
        }
        RecordComponent[] components = CelestiumSettings.class.getRecordComponents();
        check(count == components.length);
        for (RecordComponent component : components) {
            Object value = component.getAccessor().invoke(settings);
            int expected = value instanceof Boolean flag ? (flag ? 1 : 0) : (int) value;
            check(pairs.get(component.getName()) == expected);
        }
        buf.resetReaderIndex();
        expect(buf, settings);
    }

    private static void pair(FriendlyByteBuf buf, String name, int value) {
        buf.writeUtf(name);
        buf.writeVarInt(value);
    }

    private static CelestiumSettings read(FriendlyByteBuf buf) {
        return SyncCelestiumSettingsPayload.CODEC.decode(buf).settings();
    }

    private static void expect(FriendlyByteBuf buf, CelestiumSettings expected) {
        check(read(buf).equals(expected) && !buf.isReadable());
    }

    private static void reject(FriendlyByteBuf buf) {
        try {
            read(buf);
            throw new AssertionError("Invalid settings packet accepted");
        } catch (DecoderException expected) {
            buf.clear();
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected settings packet");
        }
    }
}
