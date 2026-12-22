package net.inklinggamer.celestium.mixin;

import net.inklinggamer.celestium.Celestium;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.TreeNodePosition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moves the columns of Celestium's advancements apart. Minecraft puts them side by side without a gap.
 * The gap shrinks when the tree is deep, so the whole page still fits without scrolling.
 */
@Mixin(TreeNodePosition.class)
public abstract class AdvancementSpacingMixin {
    /** The widest spread, used while the tree has 5 columns or fewer. */
    @Unique
    private static final float MAX_COLUMN_WIDTH = 1.5F;
    /** Minecraft shows 234 pixels of the page; an advancement is 26 wide and one column step is 28. Leaves 4 pixels on each side. */
    @Unique
    private static final float USABLE_WIDTH = 234.0F - 26.0F - 8.0F;
    @Unique
    private static final float COLUMN_STEP = 28.0F;

    @Inject(method = "run(Lnet/minecraft/advancements/AdvancementNode;)V", at = @At("TAIL"))
    private static void celestium$spreadColumns(AdvancementNode root, CallbackInfo info) {
        if (root.holder().id().getNamespace().equals(Celestium.MOD_ID)) {
            float lastColumn = celestium$lastColumn(root);
            float columnWidth = lastColumn <= 0.0F ? MAX_COLUMN_WIDTH : Math.min(MAX_COLUMN_WIDTH, USABLE_WIDTH / (COLUMN_STEP * lastColumn));
            celestium$spread(root, columnWidth);
        }
    }

    @Unique
    private static float celestium$lastColumn(AdvancementNode node) {
        float last = node.advancement().display().map(display -> display.getX()).orElse(0.0F);
        for (AdvancementNode child : node.children()) {
            last = Math.max(last, celestium$lastColumn(child));
        }
        return last;
    }

    @Unique
    private static void celestium$spread(AdvancementNode node, float columnWidth) {
        node.advancement().display().ifPresent(display -> display.setLocation(display.getX() * columnWidth, display.getY()));
        node.children().forEach(child -> celestium$spread(child, columnWidth));
    }
}
