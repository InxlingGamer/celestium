package net.inklinggamer.celestium.network;

import io.netty.handler.codec.DecoderException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

/** Tells a player what this server allows, before the player enters the world. */
public record SyncCelestiumSettingsPayload(CelestiumSettings settings) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncCelestiumSettingsPayload> ID =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "sync_celestium_settings"));
    private static final int MAX_SETTINGS = 64;
    private static final int MAX_NAME_LENGTH = 64;
    private record Setting(String name, ToIntFunction<CelestiumSettings> value) {
    }

    private static final List<Setting> SETTINGS = List.of(
            new Setting("celestiumVision", s -> s.celestiumVision() ? 1 : 0),
            new Setting("visionRange", CelestiumSettings::visionRange),
            new Setting("wardenChanges", s -> s.wardenChanges() ? 1 : 0),
            new Setting("growthAura", s -> s.growthAura() ? 1 : 0),
            new Setting("growthAuraRange", CelestiumSettings::growthAuraRange),
            new Setting("growthAuraSpeed", CelestiumSettings::growthAuraSpeed),
            new Setting("groundSlamCooldown", CelestiumSettings::groundSlamCooldown),
            new Setting("anvilsWithoutLimit", s -> s.anvilsWithoutLimit() ? 1 : 0),
            new Setting("dropsNeverDespawn", s -> s.dropsNeverDespawn() ? 1 : 0),
            new Setting("treeFelling", s -> s.treeFelling() ? 1 : 0),
            new Setting("veinMining", s -> s.veinMining() ? 1 : 0),
            new Setting("veinMiningLimit", CelestiumSettings::veinMiningLimit),
            new Setting("areaMining", s -> s.areaMining() ? 1 : 0),
            new Setting("doubleJump", s -> s.doubleJump() ? 1 : 0),
            new Setting("glideBoost", s -> s.glideBoost() ? 1 : 0),
            new Setting("wallClimb", s -> s.wallClimb() ? 1 : 0),
            new Setting("sculkSymbiote", s -> s.sculkSymbiote() ? 1 : 0)
    );

    public static final StreamCodec<FriendlyByteBuf, SyncCelestiumSettingsPayload> CODEC =
            StreamCodec.ofMember(SyncCelestiumSettingsPayload::write, SyncCelestiumSettingsPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(SETTINGS.size());
        for (Setting setting : SETTINGS) {
            buf.writeUtf(setting.name(), MAX_NAME_LENGTH);
            buf.writeVarInt(setting.value().applyAsInt(settings));
        }
    }

    private static SyncCelestiumSettingsPayload read(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_SETTINGS) {
            throw new DecoderException("Invalid Celestium setting count: " + count);
        }

        // Only look up names we know. Older servers can leave out newer settings.
        Map<String, Integer> values = new HashMap<>();
        for (int i = 0; i < count; i++) {
            values.put(buf.readUtf(MAX_NAME_LENGTH), buf.readVarInt());
        }
        CelestiumSettings defaults = CelestiumSettings.DEFAULTS;
        return new SyncCelestiumSettingsPayload(new CelestiumSettings(
                values.getOrDefault("celestiumVision", defaults.celestiumVision() ? 1 : 0) != 0,
                values.getOrDefault("visionRange", defaults.visionRange()),
                values.getOrDefault("wardenChanges", defaults.wardenChanges() ? 1 : 0) != 0,
                values.getOrDefault("growthAura", defaults.growthAura() ? 1 : 0) != 0,
                values.getOrDefault("growthAuraRange", defaults.growthAuraRange()),
                values.getOrDefault("growthAuraSpeed", defaults.growthAuraSpeed()),
                values.getOrDefault("groundSlamCooldown", defaults.groundSlamCooldown()),
                values.getOrDefault("anvilsWithoutLimit", defaults.anvilsWithoutLimit() ? 1 : 0) != 0,
                values.getOrDefault("dropsNeverDespawn", defaults.dropsNeverDespawn() ? 1 : 0) != 0,
                values.getOrDefault("treeFelling", defaults.treeFelling() ? 1 : 0) != 0,
                values.getOrDefault("veinMining", defaults.veinMining() ? 1 : 0) != 0,
                values.getOrDefault("veinMiningLimit", defaults.veinMiningLimit()),
                values.getOrDefault("areaMining", defaults.areaMining() ? 1 : 0) != 0,
                values.getOrDefault("doubleJump", defaults.doubleJump() ? 1 : 0) != 0,
                values.getOrDefault("glideBoost", defaults.glideBoost() ? 1 : 0) != 0,
                values.getOrDefault("wallClimb", defaults.wallClimb() ? 1 : 0) != 0,
                values.getOrDefault("sculkSymbiote", defaults.sculkSymbiote() ? 1 : 0) != 0
        ));
    }

    public static void register() {
        PayloadTypeRegistry.clientboundConfiguration().register(ID, CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> send(handler));
    }

    private static void send(ServerConfigurationPacketListenerImpl handler) {
        CelestiumSettings settings = CelestiumSettings.server();
        if (ServerConfigurationNetworking.canSend(handler, ID)) {
            ServerConfigurationNetworking.send(handler, new SyncCelestiumSettingsPayload(settings));
        } else if (!settings.celestiumVision()) {
            // Celestium 1.2.0 does not know these settings and would keep Vision. It has no translation for this text either.
            handler.disconnect(Component.literal("Celestium Vision is turned off on this server. Update Celestium to version 1.3 or newer to join."));
        } else {
            Celestium.LOGGER.warn("{} joins with an older version of Celestium that does not know the settings of this server", handler.getOwner().name());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
