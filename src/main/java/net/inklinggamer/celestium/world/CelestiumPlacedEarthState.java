package net.inklinggamer.celestium.world;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.inklinggamer.celestium.Celestium;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

public final class CelestiumPlacedEarthState extends SavedData {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "placed_earth");
    static final Codec<CelestiumPlacedEarthState> CODEC = Codec.LONG_STREAM.xmap(
            positions -> new CelestiumPlacedEarthState(new LongOpenHashSet(positions.toArray())),
            state -> state.playerPlacedEarth.longStream()
    );
    private static final SavedDataType<CelestiumPlacedEarthState> TYPE =
            new SavedDataType<>(ID, CelestiumPlacedEarthState::new, CODEC, DataFixTypes.LEVEL);

    private final LongOpenHashSet playerPlacedEarth;

    public CelestiumPlacedEarthState() {
        this(new LongOpenHashSet());
    }

    private CelestiumPlacedEarthState(LongOpenHashSet positions) {
        this.playerPlacedEarth = positions;
    }

    public static CelestiumPlacedEarthState get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean isPlayerPlaced(BlockPos pos) {
        return this.playerPlacedEarth.contains(pos.asLong());
    }

    public void set(BlockPos pos, boolean playerPlaced) {
        if (!playerPlaced) {
            this.remove(pos);
        } else if (this.playerPlacedEarth.add(pos.asLong())) {
            this.setDirty();
        }
    }

    public boolean remove(BlockPos pos) {
        if (!this.playerPlacedEarth.remove(pos.asLong())) {
            return false;
        }
        this.setDirty();
        return true;
    }

    public boolean isEmpty() {
        return this.playerPlacedEarth.isEmpty();
    }

    public int size() {
        return this.playerPlacedEarth.size();
    }

    public void move(List<BlockPos> sources, Direction direction) {
        if (this.isEmpty()) {
            return;
        }

        // A destination can also be the next source in the chain.
        boolean[] placed = new boolean[sources.size()];
        for (int i = 0; i < sources.size(); i++) {
            placed[i] = this.isPlayerPlaced(sources.get(i));
        }
        for (BlockPos source : sources) {
            this.remove(source);
        }
        for (int i = 0; i < sources.size(); i++) {
            this.set(sources.get(i).relative(direction), placed[i]);
        }
    }
}
