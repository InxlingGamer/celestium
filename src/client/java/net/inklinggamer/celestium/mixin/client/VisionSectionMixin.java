package net.inklinggamer.celestium.mixin.client;

import net.inklinggamer.celestium.client.xray.VisionOreCache;
import net.inklinggamer.celestium.client.xray.CelestiumOrePalette;
import net.inklinggamer.celestium.client.xray.OreColor;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
public abstract class VisionSectionMixin implements VisionOreCache.Section {
    @Unique private long celestium$visionRevision;
    public Object identity() { return this; }
    public long revision() { return celestium$visionRevision + ((long) CelestiumOrePalette.revision() << 32); }
    public boolean mayHaveOres() {
        LevelChunkSection section = (LevelChunkSection) (Object) this;
        return !section.hasOnlyAir() && section.maybeHas(state -> CelestiumOrePalette.getVisibleColor(state.getBlock()) != null);
    }
    public int colorAt(int x, int y, int z) {
        OreColor color = CelestiumOrePalette.getVisibleColor(((LevelChunkSection) (Object) this).getBlockState(x, y, z).getBlock());
        return color == null ? 0 : 0xff000000 | color.red() << 16 | color.green() << 8 | color.blue();
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
    private void celestium$changed(int x, int y, int z, BlockState state, boolean checkThreading,
                                  CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != state) celestium$visionRevision++;
    }

    @Inject(method = "read(Lnet/minecraft/network/FriendlyByteBuf;)V", at = @At("RETURN"))
    private void celestium$packet(FriendlyByteBuf buffer, CallbackInfo ci) {
        celestium$visionRevision++;
    }
}

