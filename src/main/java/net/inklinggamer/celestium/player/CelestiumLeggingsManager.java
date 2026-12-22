package net.inklinggamer.celestium.player;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.advancement.ModAdvancementActions;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.mixin.EntityInvoker;
import net.inklinggamer.celestium.network.SyncCelestiumThrustCooldownPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CelestiumLeggingsManager {
    private static final int DOLPHINS_GRACE_DURATION_TICKS = 40;
    private static final int DOLPHINS_GRACE_REFRESH_THRESHOLD_TICKS = 20;
    private static final int WITHER_DURATION_TICKS = 100;
    private static final int THRUST_COOLDOWN_TICKS = 60;
    private static final double THRUST_HORIZONTAL_STRENGTH = 1.2D;
    private static final double THRUST_VERTICAL_STRENGTH = 0.58D;
    private static final double STATIONARY_HORIZONTAL_SPEED_SQUARED_THRESHOLD = 1.0E-4D;
    /** Speed added in the look direction, in blocks per tick. */
    private static final double GLIDE_BOOST_STRENGTH = 1.0D;
    /** A boost never makes the player faster than this (a firework rocket reaches about 1.7), unless they already were. */
    private static final double GLIDE_BOOST_MAX_SPEED = 1.8D;
    static final int FREQUENT_FLYER_BOOSTS = 10;

    private static final Map<UUID, PlayerState> STATES = new HashMap<>();

    private CelestiumLeggingsManager() {
    }

    /** Player and mob data must not carry over into the next world. */
    public static void clear() {
        STATES.clear();
    }

    public static void tickServer(MinecraftServer server) {
        STATES.entrySet().removeIf(entry -> server.getPlayerList().getPlayer(entry.getKey()) == null);
    }

    public static void tickPlayer(ServerPlayer player) {
        if (!player.isAlive()) {
            resetPlayerState(player);
            return;
        }

        if (!isCelestiumLeggingsEquipped(player)) {
            onLeggingsRemoved(player);
            return;
        }

        applyDolphinsGrace(player);

        PlayerState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new PlayerState());
        // Game mode changes and respawns clear the flag. Forget the permission then, so it can be granted again.
        state.flightPermissionActive &= player.getAbilities().mayfly;
        if (player.onGround()) {
            state.doubleJumpUsed = false;
        }
        if (!player.isFallFlying()) {
            state.glideBoostsThisFlight = 0;
        }

        syncFlightPermission(player, state);
    }

    public static boolean isCelestiumLeggingsEquipped(Player player) {
        return CelestiumGear.isActive(player.getItemBySlot(EquipmentSlot.LEGS), ModItems.CELESTIUM_LEGGINGS);
    }

    /** The glide boost needs the Elytra Chestplate and the leggings, both active, and a glide that is already going. */
    public static boolean canGlideBoost(Player player) {
        return CelestiumSettings.of(player.level()).glideBoost() && player.isFallFlying()
                && !player.isCreative()
                && !player.isSpectator()
                && isCelestiumLeggingsEquipped(player)
                && CelestiumGear.isActive(player.getItemBySlot(EquipmentSlot.CHEST), ModItems.CELESTIUM_ELYTRA_CHESTPLATE);
    }

    /** Jump while gliding: a push in the look direction. Shares the cooldown of the double jump. */
    public static void handleGlideBoost(ServerPlayer player) {
        if (!player.isAlive() || !canGlideBoost(player)) {
            return;
        }

        PlayerState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new PlayerState());
        ServerLevel world = player.level();
        long worldTime = world.getGameTime();
        if (state.cooldownEndsAt > worldTime) {
            return;
        }

        state.cooldownEndsAt = worldTime + THRUST_COOLDOWN_TICKS;
        SyncCelestiumThrustCooldownPayload.send(player, THRUST_COOLDOWN_TICKS);
        // The server only knows the movement the client reported last.
        player.setDeltaMovement(glideBoostVelocity(player.getKnownMovement(), player.getLookAngle()));
        ((EntityInvoker) player).celestium$invokeScheduleVelocityUpdate();
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0F, 1.2F);
        world.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.5D, player.getZ(), 12, 0.2D, 0.2D, 0.2D, 0.02D);

        state.glideBoostsThisFlight++;
        if (state.glideBoostsThisFlight >= FREQUENT_FLYER_BOOSTS) {
            ModAdvancementActions.triggerFrequentFlyer(player);
        }
    }

    static Vec3 glideBoostVelocity(Vec3 velocity, Vec3 look) {
        Vec3 boosted = velocity.add(look.normalize().scale(GLIDE_BOOST_STRENGTH));
        double limit = Math.max(velocity.length(), GLIDE_BOOST_MAX_SPEED);
        return boosted.length() > limit ? boosted.normalize().scale(limit) : boosted;
    }

    public static boolean hasActiveFlightPermission(Player player) {
        if (!isCelestiumLeggingsEquipped(player)
                || !player.getAbilities().mayfly
                || hasVanillaFlightPermission(player)) {
            return false;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            PlayerState state = STATES.get(serverPlayer.getUUID());
            return state != null && state.flightPermissionActive;
        }

        return isDoubleJumpMovementEligible(player);
    }

    public static void onPlayerDamaged(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof Player player) || !isCelestiumLeggingsEquipped(player)) {
            return;
        }

        Entity attackerEntity = source.getEntity();
        if (!(attackerEntity instanceof LivingEntity attacker) || attacker == victim) {
            return;
        }

        attacker.addEffect(new MobEffectInstance(MobEffects.WITHER, WITHER_DURATION_TICKS, 1));
    }

    public static boolean handleFlightToggle(ServerPlayer player, ServerboundPlayerAbilitiesPacket packet) {
        PlayerState state = STATES.get(player.getUUID());
        if (!shouldInterceptFlightToggle(
                packet.isFlying(),
                player.isCreative(),
                player.isSpectator(),
                isCelestiumLeggingsEquipped(player),
                state != null && state.flightPermissionActive
        )) {
            return false;
        }

        ServerLevel world = player.level();
        long worldTime = world.getGameTime();
        cancelFlight(player);

        if (state.cooldownEndsAt > worldTime) {
            return true;
        }

        if (!isDoubleJumpMovementEligible(player)) {
            return true;
        }

        if (player.onGround()) {
            return true;
        }

        if (state.doubleJumpUsed) {
            return true;
        }

        state.doubleJumpUsed = true;
        state.cooldownEndsAt = worldTime + THRUST_COOLDOWN_TICKS;
        SyncCelestiumThrustCooldownPayload.send(player, THRUST_COOLDOWN_TICKS);
        launchPlayer(player, world);
        return true;
    }

    private static void applyDolphinsGrace(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(MobEffects.DOLPHINS_GRACE);
        if (current == null || current.getAmplifier() != 0 || current.getDuration() <= DOLPHINS_GRACE_REFRESH_THRESHOLD_TICKS) {
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, DOLPHINS_GRACE_DURATION_TICKS, 0, false, false, false));
        }
    }

    private static boolean isDoubleJumpMovementEligible(Player player) {
        return CelestiumSettings.of(player.level()).doubleJump()
                && !player.isCreative()
                && !player.isSpectator()
                && !player.isPassenger()
                && !player.isSwimming()
                && !player.isInWater()
                && !player.onClimbable()
                && !player.isFallFlying();
    }

    private static void syncFlightPermission(ServerPlayer player, PlayerState state) {
        boolean vanillaFlightPermission = hasVanillaFlightPermission(player);
        if (shouldRestoreVanillaAllowFlying(vanillaFlightPermission, player.getAbilities().mayfly)) {
            player.getAbilities().mayfly = true;
            player.onUpdateAbilities();
        }

        FlightPermissionSync sync = resolveFlightPermission(
                state.flightPermissionActive,
                player.getAbilities().mayfly,
                vanillaFlightPermission,
                shouldManageCelestiumFlight(vanillaFlightPermission, isDoubleJumpMovementEligible(player))
        );

        if (sync.shouldGrantPermission()) {
            player.getAbilities().mayfly = true;
            state.flightPermissionActive = true;
            player.onUpdateAbilities();
            return;
        }

        if (sync.shouldRevokePermission()) {
            clearFlightPermission(player, state, sync.shouldDisableFlightOnRevoke());
        }
    }

    private static void clearFlightPermission(ServerPlayer player, PlayerState state, boolean disableFlight) {
        if (!state.flightPermissionActive) {
            return;
        }

        state.flightPermissionActive = false;
        if (disableFlight) {
            player.getAbilities().mayfly = false;
            cancelFlight(player);
        }
    }

    private static void cancelFlight(ServerPlayer player) {
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
    }

    private static void launchPlayer(ServerPlayer player, ServerLevel world) {
        Vec3 launchVelocity = new Vec3(0.0D, THRUST_VERTICAL_STRENGTH, 0.0D);
        Vec3 horizontalVelocity = new Vec3(player.getDeltaMovement().x, 0.0D, player.getDeltaMovement().z);

        if (horizontalVelocity.lengthSqr() >= STATIONARY_HORIZONTAL_SPEED_SQUARED_THRESHOLD) {
            Vec3 look = player.getLookAngle();
            Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);

            if (horizontal.lengthSqr() < 1.0E-4D) {
                double yawRadians = Math.toRadians(player.getYRot());
                horizontal = new Vec3(-Math.sin(yawRadians), 0.0D, Math.cos(yawRadians));
            }

            launchVelocity = horizontal.normalize().scale(THRUST_HORIZONTAL_STRENGTH).add(0.0D, THRUST_VERTICAL_STRENGTH, 0.0D);
        }

        player.setDeltaMovement(launchVelocity);
        ((EntityInvoker) player).celestium$invokeScheduleVelocityUpdate();

        world.playSound(
                null,
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.FIRECHARGE_USE,
                SoundSource.PLAYERS,
                1.0F,
                1.0F
        );
        world.sendParticles(
                ParticleTypes.FLAME,
                player.getX(),
                player.getY() + 0.1D,
                player.getZ(),
                12,
                0.2D,
                0.05D,
                0.2D,
                0.02D
        );
    }

    private static void resetPlayerState(ServerPlayer player) {
        PlayerState state = STATES.remove(player.getUUID());
        if (state != null) {
            SyncCelestiumThrustCooldownPayload.send(player, 0);
        }

        releaseFlightPermission(player, state);
    }

    /** Keeps the state until the cooldown is over, so taking the leggings off and on does not skip it. */
    private static void onLeggingsRemoved(ServerPlayer player) {
        PlayerState state = STATES.get(player.getUUID());
        if (state != null && state.cooldownEndsAt <= player.level().getGameTime()) {
            STATES.remove(player.getUUID());
        }

        releaseFlightPermission(player, state);
    }

    private static void releaseFlightPermission(ServerPlayer player, PlayerState state) {
        if (state != null) {
            clearFlightPermission(player, state, shouldDisableFlightOnPermissionClear(hasVanillaFlightPermission(player)));
        }

        if (shouldRestoreVanillaAllowFlying(hasVanillaFlightPermission(player), player.getAbilities().mayfly)) {
            player.getAbilities().mayfly = true;
            player.onUpdateAbilities();
        }
    }

    static boolean hasVanillaFlightPermission(boolean creativeMode, boolean spectatorMode) {
        return creativeMode || spectatorMode;
    }

    static boolean shouldManageCelestiumFlight(boolean vanillaFlightPermission, boolean movementEligible) {
        return !vanillaFlightPermission && movementEligible;
    }

    static boolean shouldDisableFlightOnPermissionClear(boolean vanillaFlightPermission) {
        return !vanillaFlightPermission;
    }

    static boolean shouldRestoreVanillaAllowFlying(boolean vanillaFlightPermission, boolean allowFlying) {
        return vanillaFlightPermission && !allowFlying;
    }

    static boolean shouldInterceptFlightToggle(
            boolean packetFlying,
            boolean creativeMode,
            boolean spectatorMode,
            boolean leggingsEquipped,
            boolean flightPermissionActive
    ) {
        return packetFlying
                && leggingsEquipped
                && flightPermissionActive
                && !hasVanillaFlightPermission(creativeMode, spectatorMode);
    }

    static FlightPermissionSync resolveFlightPermission(
            boolean flightPermissionActive,
            boolean mayFly,
            boolean vanillaFlightPermission,
            boolean celestiumFlightEligible
    ) {
        // Flight that is already allowed belongs to another mod, so leave it alone.
        boolean shouldGrantPermission = celestiumFlightEligible && !flightPermissionActive && !mayFly;
        boolean shouldRevokePermission = flightPermissionActive && !celestiumFlightEligible;
        return new FlightPermissionSync(
                shouldGrantPermission,
                shouldRevokePermission,
                shouldRevokePermission && shouldDisableFlightOnPermissionClear(vanillaFlightPermission)
        );
    }

    private static boolean hasVanillaFlightPermission(Player player) {
        return hasVanillaFlightPermission(player.isCreative(), player.isSpectator());
    }

    private static final class PlayerState {
        private boolean doubleJumpUsed;
        private int glideBoostsThisFlight;
        private boolean flightPermissionActive;
        private long cooldownEndsAt;
    }

    record FlightPermissionSync(boolean shouldGrantPermission, boolean shouldRevokePermission, boolean shouldDisableFlightOnRevoke) {
    }
}
