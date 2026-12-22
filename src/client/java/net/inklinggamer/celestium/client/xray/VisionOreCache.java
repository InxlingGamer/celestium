package net.inklinggamer.celestium.client.xray;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntMaps;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

/** Thread-confined, bounded ore index. Unchanged sections never read their block storage again. */
public final class VisionOreCache {
    public interface Section {
        Object identity();
        long revision();
        boolean mayHaveOres();
        int colorAt(int x, int y, int z);
    }
    interface Source {
        int minY();
        int maxY();
        Section section(int x, int y, int z);
    }
    private static final class Indexed {
        Object identity;
        long revision;
        int[] ores;
        int[] visible;
        int clipMinX, clipMinY, clipMinZ, clipMaxX, clipMaxY, clipMaxZ;
        VisionBatch batch;
    }
    private final Long2ObjectOpenHashMap<Indexed> sections = new Long2ObjectOpenHashMap<>();
    private List<VisionBatch> batches = List.of();
    /** Ores in range by color, counted again only when the batches change. */
    private Int2IntMap counts = Int2IntMaps.EMPTY_MAP;
    private boolean changed;
    long blockReads;
    int sectionsScanned;

    void clear() { sections.clear(); batches = List.of(); counts = Int2IntMaps.EMPTY_MAP; changed = false; }
    List<VisionBatch> batches() { return batches; }
    Int2IntMap counts() {
        if (counts == null) {
            Int2IntOpenHashMap counted = new Int2IntOpenHashMap();
            for (VisionBatch batch : batches) for (int color : batch.oreColors) counted.addTo(color, 1);
            counts = Int2IntMaps.unmodifiable(counted);
        }
        return counts;
    }

    static Source source(ClientLevel world) {
        return new Source() {
            public int minY() { return world.getMinY(); }
            public int maxY() { return world.getMaxY(); }
            public Section section(int x, int y, int z) {
                if (!world.hasChunk(x, z)) return null;
                LevelChunkSection section = world.getChunk(x, z).getSection(world.getSectionIndex(y << 4));
                return (Section) section;
            }
        };
    }

    /** complete=true guarantees the entire current cube is ready in this tick. Prewarming scans at most one section. */
    void refresh(Source source, BlockPos origin, int range, boolean complete) {
        int minX = origin.getX() - range, maxX = origin.getX() + range;
        int minY = Math.max(source.minY(), origin.getY() - range), maxY = Math.min(source.maxY(), origin.getY() + range);
        int minZ = origin.getZ() - range, maxZ = origin.getZ() + range;
        int sx0 = minX >> 4, sx1 = maxX >> 4, sy0 = minY >> 4, sy1 = maxY >> 4, sz0 = minZ >> 4, sz1 = maxZ >> 4;
        var iterator = sections.long2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            long key = iterator.next().getLongKey();
            int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
            if (x < sx0 || x > sx1 || y < sy0 || y > sy1 || z < sz0 || z > sz1) { iterator.remove(); changed = true; }
        }
        int scanned = 0;
        for (int x = sx0; x <= sx1; x++) for (int z = sz0; z <= sz1; z++) for (int y = sy0; y <= sy1; y++) {
            long key = BlockPos.asLong(x, y, z);
            Section section = source.section(x, y, z);
            Indexed index = sections.get(key);
            if (section == null) {
                if (sections.remove(key) != null) changed = true;
                continue;
            }
            boolean rescan = index == null || index.identity != section.identity() || index.revision != section.revision();
            if (rescan) {
                if (!complete && scanned >= 1) continue;
                Indexed previous = index;
                index = new Indexed();
                if (previous != null) {
                    index.batch = previous.batch;
                    index.visible = previous.visible;
                }
                index.identity = section.identity();
                index.revision = section.revision();
                IntArrayList ores = new IntArrayList();
                if (section.mayHaveOres()) {
                    for (int ly = 0; ly < 16; ly++) for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
                        int color = section.colorAt(lx, ly, lz);
                        blockReads++;
                        if (color != 0) { ores.add(lx | ly << 8 | lz << 4); ores.add(color); }
                    }
                }
                index.ores = ores.toIntArray();
                sections.put(key, index);
                scanned++;
                sectionsScanned++;
            }
            int cx0 = Math.max(0, minX - (x << 4)), cx1 = Math.min(15, maxX - (x << 4));
            int cy0 = Math.max(0, minY - (y << 4)), cy1 = Math.min(15, maxY - (y << 4));
            int cz0 = Math.max(0, minZ - (z << 4)), cz1 = Math.min(15, maxZ - (z << 4));
            if (rescan || index.clipMinX != cx0 || index.clipMaxX != cx1 || index.clipMinY != cy0 || index.clipMaxY != cy1 || index.clipMinZ != cz0 || index.clipMaxZ != cz1) {
                IntArrayList visible = new IntArrayList();
                for (int i = 0; i < index.ores.length; i += 2) {
                    int p = index.ores[i], lx = p & 15, ly = (p >> 8) & 15, lz = (p >> 4) & 15;
                    if (lx >= cx0 && lx <= cx1 && ly >= cy0 && ly <= cy1 && lz >= cz0 && lz <= cz1) { visible.add(p); visible.add(index.ores[i + 1]); }
                }
                int[] clipped = visible.toIntArray();
                if (!Arrays.equals(index.visible, clipped)) {
                    index.visible = clipped;
                    index.batch = new VisionBatch(x << 4, y << 4, z << 4, clipped);
                    changed = true;
                }
                index.clipMinX = cx0; index.clipMaxX = cx1; index.clipMinY = cy0; index.clipMaxY = cy1; index.clipMinZ = cz0; index.clipMaxZ = cz1;
            }
        }
        if (changed) {
            List<VisionBatch> next = new ArrayList<>();
            for (Indexed index : sections.values()) if (index.batch != null && index.batch.oreCount() != 0) next.add(index.batch);
            batches = List.copyOf(next);
            counts = null;
            changed = false;
        }
    }
}

