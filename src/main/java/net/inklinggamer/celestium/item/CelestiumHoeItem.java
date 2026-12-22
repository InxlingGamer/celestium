package net.inklinggamer.celestium.item;

import net.inklinggamer.celestium.player.CelestiumHoeManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public class CelestiumHoeItem extends HoeItem {
    public CelestiumHoeItem(Properties settings) {
        super(ModToolMaterials.CELESTIUM, -4.0F, 0.0F, settings);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (CelestiumGear.isDormant(context.getItemInHand())) {
            return InteractionResult.PASS;
        }

        if (context.getPlayer() == null || !CelestiumHoeHelper.canHarvest(context.getLevel(), context.getClickedPos())) {
            return super.useOn(context);
        }

        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        boolean harvested = CelestiumHoeManager.harvestAndReplant(
                (ServerLevel) context.getLevel(),
                context.getPlayer(),
                context.getHand(),
                context.getClickedPos()
        );
        return harvested ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }
}
