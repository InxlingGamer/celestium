package net.inklinggamer.celestium.client.xray;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import java.util.List;
import java.util.ArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/** Thread-confined, bounded ore index. Unchanged sections never read their block storage again. */
public final class VisionOreCache {
    static final int RADIUS = 16;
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
        int clipMinX, clipMinY, clipMinZ, clipMaxX, clipMaxY, clipMaxZ;
        VisionBatch batch;
    }
    private final Long2ObjectOpenHashMap<Indexed> sections = new Long2ObjectOpenHashMap<>();
    private List<VisionBatch> batches = List.of();
    private boolean changed;
    long blockReads;
    int sectionsScanned;

    void clear() { sections.clear(); batches = List.of(); changed = false; }
    List<VisionBatch> batches() { return batches; }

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
    void refresh(Source source, BlockPos origin, boolean complete) {
        int minX = origin.getX() - RADIUS, maxX = origin.getX() + RADIUS;
        int minY = Math.max(source.minY(), origin.getY() - RADIUS), maxY = Math.min(source.maxY(), origin.getY() + RADIUS);
        int minZ = origin.getZ() - RADIUS, maxZ = origin.getZ() + RADIUS;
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
            if (index == null || index.identity != section.identity() || index.revision != section.revision()) {
                if (!complete && scanned >= 1) continue;
                index = new Indexed();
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
                changed = true;
            }
            int cx0 = Math.max(0, minX - (x << 4)), cx1 = Math.min(15, maxX - (x << 4));
            int cy0 = Math.max(0, minY - (y << 4)), cy1 = Math.min(15, maxY - (y << 4));
            int cz0 = Math.max(0, minZ - (z << 4)), cz1 = Math.min(15, maxZ - (z << 4));
            if (index.batch == null || index.clipMinX != cx0 || index.clipMaxX != cx1 || index.clipMinY != cy0 || index.clipMaxY != cy1 || index.clipMinZ != cz0 || index.clipMaxZ != cz1) {
                IntArrayList visible = new IntArrayList();
                for (int i = 0; i < index.ores.length; i += 2) {
                    int p = index.ores[i], lx = p & 15, ly = (p >> 8) & 15, lz = (p >> 4) & 15;
                    if (lx >= cx0 && lx <= cx1 && ly >= cy0 && ly <= cy1 && lz >= cz0 && lz <= cz1) { visible.add(p); visible.add(index.ores[i + 1]); }
                }
                index.batch = new VisionBatch(x << 4, y << 4, z << 4, visible.toIntArray());
                index.clipMinX = cx0; index.clipMaxX = cx1; index.clipMinY = cy0; index.clipMaxY = cy1; index.clipMinZ = cz0; index.clipMaxZ = cz1;
                changed = true;
            }
        }
        if (changed) {
            List<VisionBatch> next = new ArrayList<>();
            for (Indexed index : sections.values()) if (index.batch != null && index.batch.oreCount() != 0) next.add(index.batch);
            batches = List.copyOf(next);
            changed = false;
        }
    }
}

