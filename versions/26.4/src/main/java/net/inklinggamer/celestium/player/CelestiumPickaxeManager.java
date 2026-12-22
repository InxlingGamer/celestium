package net.inklinggamer.celestium.player;

import net.inklinggamer.celestium.config.CelestiumSettings;
import net.inklinggamer.celestium.advancement.ModAdvancementActions;
import net.inklinggamer.celestium.item.CelestiumPickaxeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.inklinggamer.celestium.util.BlockSounds;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CelestiumPickaxeManager {
    private static final int ADVANCEMENT_VEIN_ORES = 20;
    private static final ThreadLocal<Boolean> AREA_BREAK_IN_PROGRESS = ThreadLocal.withInitial(() -> false);

    private static final Map<UUID, PlayerState> STATES = new HashMap<>();

    private CelestiumPickaxeManager() {
    }

    /** Player and mob data must not carry over into the next world. */
    public static void clear() {
        STATES.clear();
    }

    public static void tickServer(MinecraftServer server) {
        STATES.entrySet().removeIf(entry -> server.getPlayerList().getPlayer(entry.getKey()) == null || entry.getValue().canDiscard());
    }

    public static boolean isHoldingCelestiumPickaxe(ServerPlayer player) {
        return CelestiumPickaxeHelper.isActivePickaxe(player.getMainHandItem());
    }

    public static boolean isCelestiumPickaxeHeldForXp(Player player) {
        return CelestiumPickaxeHelper.isActivePickaxe(player.getMainHandItem())
                || CelestiumPickaxeHelper.isActivePickaxe(player.getOffhandItem());
    }

    public static boolean isAreaMiningEnabled(ServerPlayer player) {
        return CelestiumSettings.server().areaMining() && isHoldingCelestiumPickaxe(player)
                && CelestiumPickaxeHelper.isAreaMiningEnabled(player.getMainHandItem());
    }

    public static HitResult getCurrentTarget(ServerPlayer player) {
        return player.pick(player.blockInteractionRange(), 1.0F, false);
    }

    public static boolean canToggleAreaMining(ServerPlayer player, HitResult hitResult) {
        return CelestiumSettings.server().areaMining() && CelestiumPickaxeHelper.canToggleAreaMining(
                player,
                player.level(),
                hitResult,
                player.gameMode.getGameModeForPlayer()
        );
    }

    public static boolean isValidMiningTarget(ServerPlayer player, BlockPos pos) {
        return CelestiumPickaxeHelper.isValidMiningTarget(
                player,
                player.level(),
                pos,
                player.gameMode.getGameModeForPlayer()
        );
    }

    public static boolean toggleAreaMining(ServerPlayer player) {
        return CelestiumPickaxeHelper.toggleAreaMining(player.getMainHandItem());
    }

    public static void beginMiningSelection(ServerPlayer player, BlockPos pos, Direction face) {
        if (!CelestiumSettings.server().areaMining() || !isHoldingCelestiumPickaxe(player)
                || !CelestiumPickaxeHelper.isAreaMiningCenterEligible(
                        player,
                        player.level(),
                        pos,
                        player.gameMode.getGameModeForPlayer()
                )) {
            clearMiningSelection(player);
            return;
        }

        PlayerState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new PlayerState());
        state.miningCenter = pos.immutable();
        state.miningFace = face;
    }

    public static void clearMiningSelection(ServerPlayer player) {
        PlayerState state = STATES.get(player.getUUID());
        if (state == null) {
            return;
        }

        state.miningCenter = null;
        state.miningFace = null;
        if (state.canDiscard()) {
            STATES.remove(player.getUUID());
        }
    }

    public static void onBlockBroken(
            ServerPlayer player,
            ServerPlayerGameMode interactionManager,
            BlockPos centerPos,
            BlockState centerState,
            ItemStack breakingTool
    ) {
        if (AREA_BREAK_IN_PROGRESS.get()) {
            return;
        }

        boolean areaMiningEnabled = isAreaMiningEnabled(player);
        PlayerState state = STATES.get(player.getUUID());
        boolean hasStoredAreaBreak = state != null
                && state.miningCenter != null
                && state.miningFace != null
                && CelestiumPickaxeHelper.shouldProcessStoredAreaBreak(areaMiningEnabled, state.miningCenter.equals(centerPos));
        List<BlockPos> areaTargets = hasStoredAreaBreak
                ? celestium$getStoredAreaMiningTargets(player, centerPos, state.miningFace)
                : List.of();
        Set<BlockPos> veinTargets = new LinkedHashSet<>();

        if (CelestiumSettings.server().veinMining() && CelestiumPickaxeHelper.shouldApplyVeinMining(
                CelestiumPickaxeHelper.isActivePickaxe(breakingTool),
                player.isShiftKeyDown()
        )) {
            celestium$collectVeinTargets(player, centerPos, centerState, breakingTool, veinTargets);
            for (BlockPos targetPos : areaTargets) {
                celestium$collectVeinTargets(
                        player,
                        targetPos,
                        player.level().getBlockState(targetPos),
                        breakingTool,
                        veinTargets
                );
            }
        }

        List<BlockPos> secondaryTargets = CelestiumPickaxeHelper.combineSecondaryBreakTargets(centerPos, areaTargets, veinTargets);
        boolean veinMiningActivated = !veinTargets.isEmpty();
        if (secondaryTargets.isEmpty()) {
            if (!areaMiningEnabled || hasStoredAreaBreak) {
                clearMiningSelection(player);
            }
            return;
        }

        int oresMined = veinTargets.contains(centerPos) ? 1 : 0;
        AREA_BREAK_IN_PROGRESS.set(true);
        try {
            for (BlockPos targetPos : secondaryTargets) {
                // Without the tool the remaining blocks would be destroyed and drop nothing.
                if (!isHoldingCelestiumPickaxe(player)) {
                    break;
                }

                // Vanilla checks spawn protection and the world border only for the block the player clicked.
                if (!player.level().mayInteract(player, targetPos)) {
                    continue;
                }

                BlockState targetState = player.level().getBlockState(targetPos);
                CelestiumPickaxeHelper.synchronizeEnchantAndModeComponents(player.getMainHandItem(), breakingTool);
                if (interactionManager.destroyBlock(targetPos) && veinMiningActivated) {
                    celestium$playSecondaryBreakSound(player, targetPos, targetState);
                    oresMined += veinTargets.contains(targetPos) ? 1 : 0;
                }
            }
        } finally {
            AREA_BREAK_IN_PROGRESS.set(false);
            if (!areaMiningEnabled || hasStoredAreaBreak) {
                clearMiningSelection(player);
            }
        }

        if (veinMiningActivated) {
            CelestiumStatistics.add(player, CelestiumStatistics.Stat.ORES_VEIN_MINED, oresMined);
        }
        if (oresMined >= ADVANCEMENT_VEIN_ORES) {
            ModAdvancementActions.triggerMotherlode(player);
        }
    }

    public static boolean toggleEnchantMode(ItemStack stack, ServerPlayer player) {
        return CelestiumPickaxeHelper.toggleEnchantMode(stack, player.registryAccess());
    }

    public static float getAreaMiningDelta(ServerPlayer player, BlockPos centerPos, float fallbackDelta) {
        PlayerState state = getActiveMiningState(player, centerPos);
        if (state == null) {
            return fallbackDelta;
        }

        float areaMiningDelta = CelestiumPickaxeHelper.getAreaMiningTargets(
                player,
                player.level(),
                centerPos,
                state.miningFace,
                player.gameMode.getGameModeForPlayer()
        ).effectiveBreakingDelta();
        return areaMiningDelta > 0.0F ? areaMiningDelta : fallbackDelta;
    }

    public static List<BlockPos> getAreaMiningTargets(ServerPlayer player, BlockPos centerPos) {
        PlayerState state = getActiveMiningState(player, centerPos);
        if (state == null) {
            return List.of();
        }

        return CelestiumPickaxeHelper.getAreaMiningTargets(
                player,
                player.level(),
                centerPos,
                state.miningFace,
                player.gameMode.getGameModeForPlayer()
        ).positions();
    }

    private static PlayerState getActiveMiningState(ServerPlayer player, BlockPos centerPos) {
        // The cheap mode check comes first, so mining with any other tool does not calculate the block's speed again.
        if (!isAreaMiningEnabled(player) || !CelestiumPickaxeHelper.isAreaMiningCenterEligible(
                player,
                player.level(),
                centerPos,
                player.gameMode.getGameModeForPlayer()
        )) {
            return null;
        }

        PlayerState state = STATES.get(player.getUUID());
        if (state == null || state.miningCenter == null || state.miningFace == null || !state.miningCenter.equals(centerPos)) {
            return null;
        }

        return state;
    }

    private static List<BlockPos> celestium$getStoredAreaMiningTargets(ServerPlayer player, BlockPos centerPos, Direction face) {
        return CelestiumPickaxeHelper.getMiningPlane(centerPos, face).stream()
                .filter(pos -> CelestiumPickaxeHelper.getMiningDelta(
                        player,
                        player.level(),
                        pos,
                        player.gameMode.getGameModeForPlayer()
                ) > 0.0F)
                .map(BlockPos::immutable)
                .toList();
    }

    private static void celestium$collectVeinTargets(
            ServerPlayer player,
            BlockPos centerPos,
            BlockState centerState,
            ItemStack breakingTool,
            Set<BlockPos> veinTargets
    ) {
        int limit = CelestiumSettings.server().veinMiningLimit();
        if (veinTargets.size() >= limit || veinTargets.contains(centerPos)) {
            return;
        }
        for (BlockPos targetPos : CelestiumPickaxeHelper.getVeinMiningTargets(
                player,
                player.level(),
                centerPos,
                centerState,
                player.gameMode.getGameModeForPlayer(),
                breakingTool
        )) {
            // One limit per click, also when 3x3 mining touches several veins.
            if (veinTargets.size() >= limit) {
                return;
            }

            veinTargets.add(targetPos);
        }
    }

    private static void celestium$playSecondaryBreakSound(ServerPlayer player, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return;
        }

        BlockSounds soundGroup = BlockSounds.of(state, player.level());
        if (soundGroup == null || soundGroup.getVolume() <= 0.0F) {
            return;
        }

        player.level().playSound(
                null,
                pos,
                soundGroup.getBreakSound(),
                SoundSource.BLOCKS,
                soundGroup.getVolume(),
                soundGroup.getPitch()
        );
    }

    private static final class PlayerState {
        private BlockPos miningCenter;
        private Direction miningFace;

        private boolean canDiscard() {
            return this.miningCenter == null && this.miningFace == null;
        }
    }
}
