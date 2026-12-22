package net.inklinggamer.celestium.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.inklinggamer.celestium.item.ModItems;
import net.inklinggamer.celestium.player.CelestiumAxeManager;
import net.inklinggamer.celestium.player.CelestiumPickaxeManager;
import net.inklinggamer.celestium.player.CelestiumShovelManager;
import net.inklinggamer.celestium.player.CelestiumTreeFellingManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerInteractionManagerMixin {
    @Shadow
    @Final
    protected ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"))
    private void celestium$trackCelestiumPickaxeMiningFace(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction, int worldHeight, int sequence, CallbackInfo ci) {
        if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            CelestiumPickaxeManager.beginMiningSelection(this.player, pos, direction);
            CelestiumShovelManager.beginMiningSelection(this.player, pos, direction);
            return;
        }

        if (action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
            CelestiumPickaxeManager.clearMiningSelection(this.player);
            CelestiumShovelManager.clearMiningSelection(this.player);
        }
    }

    @Redirect(
            method = "handleBlockBreakAction",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"
            )
    )
    private float celestium$useSlowestAreaMiningDelta(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        float vanillaDelta = state.getDestroyProgress(player, world, pos);
        float adjustedDelta = CelestiumPickaxeManager.getAreaMiningDelta(this.player, pos, vanillaDelta);
        return CelestiumShovelManager.getAreaMiningDelta(this.player, pos, adjustedDelta);
    }

    @Redirect(
            method = "incrementDestroyProgress",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"
            )
    )
    private float celestium$useSlowestAreaMiningDeltaWhileContinuing(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        float vanillaDelta = state.getDestroyProgress(player, world, pos);
        float adjustedDelta = CelestiumPickaxeManager.getAreaMiningDelta(this.player, pos, vanillaDelta);
        return CelestiumShovelManager.getAreaMiningDelta(this.player, pos, adjustedDelta);
    }

    // Wrapping keeps the captured block in local variables, so a break that another mod denies leaves nothing behind.
    @WrapMethod(method = "destroyBlock")
    private boolean celestium$applyCelestiumToolEffects(BlockPos pos, Operation<Boolean> original) {
        BlockPos brokenPos = pos.immutable();
        BlockState brokenState = this.player.level().getBlockState(brokenPos);
        // Only the Celestium pickaxe, shovel and axe use the tool and the block entity after the break, so a normal tool is not copied.
        ItemStack heldTool = this.player.getMainHandItem();
        boolean celestiumTool = heldTool.is(ModItems.CELESTIUM_PICKAXE) || heldTool.is(ModItems.CELESTIUM_SHOVEL) || heldTool.is(ModItems.CELESTIUM_AXE);
        BlockEntity brokenBlockEntity = celestiumTool ? this.player.level().getBlockEntity(brokenPos) : null;
        ItemStack breakingTool = celestiumTool ? heldTool.copy() : ItemStack.EMPTY;
        CelestiumTreeFellingManager.Plan plan = heldTool.is(ModItems.CELESTIUM_AXE)
                ? CelestiumTreeFellingManager.beforeBreak(this.player, brokenPos, heldTool) : null;
        if (!original.call(pos)) {
            return false;
        }

        ServerPlayerGameMode interactionManager = (ServerPlayerGameMode) (Object) this;
        CelestiumPickaxeManager.onBlockBroken(this.player, interactionManager, brokenPos, brokenState, breakingTool);
        CelestiumShovelManager.onBlockBroken(this.player, interactionManager, brokenPos, brokenState, brokenBlockEntity, breakingTool);
        CelestiumAxeManager.onBlockBroken(this.player, brokenPos, brokenState, brokenBlockEntity, breakingTool);
        if (plan != null) {
            CelestiumTreeFellingManager.afterBreak(this.player, interactionManager, plan);
        }
        return true;
    }
}
