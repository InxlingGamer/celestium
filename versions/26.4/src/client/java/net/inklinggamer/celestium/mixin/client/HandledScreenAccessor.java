package net.inklinggamer.celestium.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface HandledScreenAccessor {
    @Accessor("leftPos")
    int celestium$getX();

    @Accessor("topPos")
    int celestium$getY();

    @Invoker("getHoveredSlot")
    SlotWidget celestium$getFocusedSlotWidget();
}
