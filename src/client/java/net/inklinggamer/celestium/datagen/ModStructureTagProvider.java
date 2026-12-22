package net.inklinggamer.celestium.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.inklinggamer.celestium.player.CelestiumSlamTarget;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.concurrent.CompletableFuture;

public class ModStructureTagProvider extends FabricTagsProvider<Structure> {
    public ModStructureTagProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registriesFuture) {
        super(output, Registries.STRUCTURE, registriesFuture);
    }

    @Override
    protected void addTags(HolderLookup.Provider wrapperLookup) {
        builder(CelestiumSlamTarget.tag(Level.OVERWORLD.identifier(), 0)).add(BuiltinStructures.TRIAL_CHAMBERS);
        builder(CelestiumSlamTarget.tag(Level.OVERWORLD.identifier(), -1)).add(BuiltinStructures.ANCIENT_CITY);
        builder(CelestiumSlamTarget.tag(Level.NETHER.identifier(), 0)).add(BuiltinStructures.FORTRESS);
    }
}
