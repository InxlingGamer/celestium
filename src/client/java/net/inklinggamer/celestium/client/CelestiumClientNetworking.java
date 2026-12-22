package net.inklinggamer.celestium.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.inklinggamer.celestium.client.xray.CelestiumXrayController;
import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.network.SyncCelestiumAutoReplantPayload;
import net.inklinggamer.celestium.network.SyncCelestiumRagePayload;
import net.inklinggamer.celestium.network.SyncCelestiumSettingsPayload;
import net.inklinggamer.celestium.network.SyncCelestiumSlamCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumStatisticsPayload;
import net.inklinggamer.celestium.network.SyncCelestiumSpearStunCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumThrustCooldownPayload;
import net.inklinggamer.celestium.network.SyncCelestiumTreePreviewPayload;
import net.inklinggamer.celestium.network.SyncCelestiumSlamTargetPayload;
import net.inklinggamer.celestium.network.SyncCelestiumTrialChamberMarkerPayload;
import net.inklinggamer.celestium.network.SyncCelestiumWallClimbStatePayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class CelestiumClientNetworking {
    private CelestiumClientNetworking() {
    }

    public static void registerReceivers() {
        // The values of the last server must not count on the next one, which may not send any.
        ClientConfigurationConnectionEvents.INIT.register((handler, client) -> CelestiumSettings.setClient(CelestiumSettings.DEFAULTS));
        // The slam cooldown belongs to one server and one player.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            CelestiumSlamCooldownHud.reset();
            CelestiumTreePreview.reset();
            CelestiumStatisticsClient.reset();
        }));
        // The server forgets the choice when the player leaves.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sendAutoReplant());
        ClientConfigurationNetworking.registerGlobalReceiver(SyncCelestiumSettingsPayload.ID, (payload, context) -> CelestiumSettings.setClient(payload.settings()));
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumRagePayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumRageHud.syncStacks(payload.stacks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumStatisticsPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumStatisticsClient.receive(payload.counts()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumSlamCooldownPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumSlamCooldownHud.syncCooldown(payload.remainingTicks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumSpearStunCooldownPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumSpearStunCooldownHud.syncCooldown(payload.remainingTicks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumThrustCooldownPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumThrustCooldownHud.syncCooldown(payload.remainingTicks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumSlamTargetPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumShovelClient.syncSlamTarget(
                        payload.pos(), payload.dimensionId(), payload.durationTicks(), payload.target()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumTrialChamberMarkerPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumShovelClient.syncTrialChamberMarker(
                        payload.pos(), payload.dimensionId(), payload.durationTicks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumTreePreviewPayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumTreePreview.receive(payload.pos(), payload.blocks()))
        );
        ClientPlayNetworking.registerGlobalReceiver(SyncCelestiumWallClimbStatePayload.ID, (payload, context) ->
                context.client().execute(() -> CelestiumBootsClient.syncWallClimbState(
                        payload.active(), payload.wallDirection(), payload.velocity()))
        );
    }

    /** Only to a server with this version of Celestium: older ones and servers without it do not know the packet. */
    public static void sendAutoReplant() {
        if (ClientPlayNetworking.canSend(SyncCelestiumAutoReplantPayload.ID)) {
            ClientPlayNetworking.send(new SyncCelestiumAutoReplantPayload(CelestiumClientOptions.isAutoReplantEnabled()));
        }
    }

    public static void send(CustomPacketPayload payload) {
        ClientPlayNetworking.send(payload);
    }
}
