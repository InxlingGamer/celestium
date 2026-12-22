package net.inklinggamer.celestium.client.xray;

import net.inklinggamer.celestium.ProjectFiles;
import net.minecraft.core.BlockPos;
import java.util.HashMap;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class CelestiumVisionTest {
    static final class FakeSection implements VisionOreCache.Section {
        long revision;
        int reads;
        final int[] colors = new int[4096];
        public Object identity() { return this; }
        public long revision() { return revision; }
        public boolean mayHaveOres() { for (int c : colors) if (c != 0) return true; return false; }
        public int colorAt(int x, int y, int z) { reads++; return colors[x | z << 4 | y << 8]; }
        void put(int x, int y, int z, int color) { colors[x | z << 4 | y << 8] = color; revision++; }
    }
    static final class FakeWorld implements VisionOreCache.Source {
        final Map<Long, FakeSection> sections = new HashMap<>();
        int min = -64, max = 319;
        public int minY() { return min; }
        public int maxY() { return max; }
        public VisionOreCache.Section section(int x, int y, int z) { return sections.get(BlockPos.asLong(x, y, z)); }
        FakeSection add(int x, int y, int z) { FakeSection s = new FakeSection(); sections.put(BlockPos.asLong(x,y,z), s); return s; }
        void put(int x, int y, int z, int color) {
            FakeSection s = sections.computeIfAbsent(BlockPos.asLong(x >> 4,y >> 4,z >> 4), k -> new FakeSection());
            s.put(x & 15,y & 15,z & 15,color);
        }
    }
    static int count(VisionOreCache cache) { return cache.batches().stream().mapToInt(VisionBatch::oreCount).sum(); }

    private static VisionBatch batchAt(VisionOreCache cache, int x) {
        return cache.batches().stream().filter(batch -> batch.x == x).findFirst().orElseThrow();
    }

    private static void batchReuseAndCounts() {
        FakeWorld world = new FakeWorld();
        int cyan = 0xff66ffff, gold = 0xffffd700;
        world.put(-15,0,0,cyan);
        world.put(16,0,0,gold);
        world.put(17,0,0,gold);
        VisionOreCache cache = new VisionOreCache();
        cache.refresh(world,BlockPos.ZERO,16,true);
        VisionBatch left = batchAt(cache,-16), right = batchAt(cache,16);
        check(cache.counts().equals(Map.of(cyan,1,gold,1)),"initial counts");

        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(batchAt(cache,-16) == left,"changed clip keeps identical visible ores");
        check(batchAt(cache,16) != right && batchAt(cache,16).oreCount() == 2,"entering ore rebuilds its batch");

        var batches = cache.batches();
        world.put(-16,0,0,gold);
        world.add(1,0,0).put(0,0,0,gold);
        world.put(17,0,0,gold);
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(cache.batches() == batches,"revision and replacement with identical visible ores keep batches");
        world.put(-15,0,0,gold);
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(batchAt(cache,-16) != left && batchAt(cache,-16).oreColors[0] == gold,"color alone rebuilds a batch");

        for (int x : new int[]{2,3,0,1}) {
            cache.refresh(world,new BlockPos(x,0,0),16,true);
        }
        Map<Integer,Integer> recount = new HashMap<>();
        for (VisionBatch batch : cache.batches()) for (int color : batch.oreColors) recount.merge(color,1,Integer::sum);
        check(cache.counts().equals(recount) && recount.equals(Map.of(gold,3)),"lazy counts match a full recount after moves");
        cache.clear();
        check(cache.counts().isEmpty(),"clearing drops cached counts");
    }

    public static void main(String[] args) throws Exception {
        batchReuseAndCounts();
        FakeWorld world = new FakeWorld();
        world.put(-16,-16,-16,0xff66ffff); world.put(16,16,16,0xffffd700);
        world.put(17,0,0,0xffffd700); world.put(-17,0,0,0xffffd700);
        VisionOreCache cache = new VisionOreCache();
        cache.refresh(world,BlockPos.ZERO,16,true);
        check(count(cache) == 2,"complete first activation and exact inclusive corners");
        long reads = cache.blockReads;
        var batches = cache.batches();
        for (int i=0;i<40;i++) cache.refresh(world,BlockPos.ZERO,16,true);
        check(cache.blockReads == reads && cache.batches() == batches,"unchanged cache reads no blocks and reuses immutable batches");
        try { batches.clear(); throw new AssertionError("mutable batches"); } catch (UnsupportedOperationException expected) {}
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(count(cache) == 2,"movement replaces exiting ore with newly in-range ore");
        check(cache.blockReads == reads,"movement reuses sections");
        world.put(17,0,0,0);
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(count(cache) == 1,"mined ore removed next tick");
        world.put(17,0,0,0xff123456);
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(count(cache) == 2,"new ore included next tick");
        FakeSection replacement = world.add(1,0,0); replacement.put(1,0,0,0xffabcdef);
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(count(cache) == 2,"section packet replacement identity");
        world.sections.remove(BlockPos.asLong(1,0,0));
        cache.refresh(world,new BlockPos(1,0,0),16,true);
        check(count(cache) == 1,"unloaded chunk never retains outlines");
        cache.clear(); check(cache.batches().isEmpty(),"world and helmet clearing");
        FakeWorld empty = new FakeWorld(); empty.add(0,0,0);
        cache.refresh(empty,BlockPos.ZERO,16,true);
        check(count(cache) == 0 && empty.sections.values().iterator().next().reads == 0,"palette skipping");
        FakeWorld bounded = new FakeWorld(); bounded.min = 0; bounded.max = 2;
        bounded.put(0,0,0,0xff123456); bounded.put(0,2,0,0xff123456); bounded.put(0,3,0,0xff123456);
        cache.clear(); cache.refresh(bounded,BlockPos.ZERO,16,true);
        check(count(cache) == 2,"inclusive build height");
        FakeWorld preload = new FakeWorld(); preload.put(0,0,0,0xff123456); preload.put(16,0,0,0xff123456);
        cache.clear(); int scanned = cache.sectionsScanned;
        cache.refresh(preload,BlockPos.ZERO,16,false);
        check(cache.sectionsScanned - scanned == 1,"bounded disabled prewarming");
        cache.refresh(preload,BlockPos.ZERO,16,true);
        check(count(cache) == 2,"activation completes missing prewarm sections immediately");
        FakeWorld ranged = new FakeWorld(); for (int x : new int[]{1,2,40,41}) ranged.put(x,0,0,0xff123456); ranged.put(0,-40,40,0xff123456);
        cache.clear(); cache.refresh(ranged,BlockPos.ZERO,1,true); check(count(cache) == 1,"range 1 shows only the neighbor");
        cache.refresh(ranged,BlockPos.ZERO,40,true); check(count(cache) == 4,"a larger range adds far ores");
        cache.refresh(ranged,BlockPos.ZERO,1,true); check(count(cache) == 1,"a smaller range removes them again");
        String renderer = read("CelestiumXrayRenderer.java");
        check(renderer.contains("CompareOp.ALWAYS_PASS, false") && renderer.contains("cullFrustum.isVisible"),"through-wall and view-only culling");
        check(!renderer.contains("List.copyOf") && !renderer.contains("Vector3f"),"no frame list copy or normal allocation");
        String controller = read("CelestiumXrayController.java");
        check(controller.contains("CelestiumGear.isActive(helmet, ModItems.CELESTIUM_HELMET)") && controller.contains("helmetEquipped && xrayEnabledByPlayer"),"active Celestium helmet and toggle gates");
        check(controller.contains("currentWorld != client.level") && controller.contains("currentWorld != Minecraft.getInstance().level"),"world isolation");
        check(controller.contains("CelestiumXrayIrisCompat.isShadowPass()"),"shadow pass exclusion");
        checkGeometry();
        benchmark();
        System.out.println("Celestium Vision cache/lifecycle/boundary regression checks passed");
    }
    private static void checkGeometry() {
        class Sink implements com.mojang.blaze3d.vertex.VertexConsumer {
            // Only part of the interface from Minecraft 26.3, so no @Override.
            public com.mojang.blaze3d.vertex.VertexConsumer setUv3(float u, float v) { return this; }
            int vertices, color;
            float firstX,firstY,firstZ,secondX,nx,ny,nz,width;
            public Sink addVertex(float x,float y,float z){vertices++;if(vertices==1){firstX=x;firstY=y;firstZ=z;}if(vertices==2)secondX=x;return this;}
            public Sink setColor(int color){this.color=color;return this;}
            public Sink setColor(int r,int g,int b,int a){return setColor(a<<24|r<<16|g<<8|b);}
            public Sink setNormal(float x,float y,float z){if(vertices==1){nx=x;ny=y;nz=z;}return this;}
            public Sink setLineWidth(float width){this.width=width;return this;}
            public Sink setUv(float u,float v){return this;} public Sink setUv1(int u,int v){return this;} public Sink setUv2(int u,int v){return this;}
        }
        check(new VisionBatch(0,0,0,new int[]{0,0xff66ffff,1,0xff66ffff}).edgeCount()==20,"coincident same-color edges are drawn once");
        check(new VisionBatch(0,0,0,new int[]{0,0xff66ffff,1,0xffffd700}).edgeCount()==24,"different-color edges remain distinct");
        Sink sink=new Sink();
        var poses=new com.mojang.blaze3d.vertex.PoseStack();
        poses.translate(10,20,30);poses.scale(2,3,4);
        new VisionBatch(0,0,0,new int[]{3|4<<8|5<<4,0xff66ffff}).render(poses.last(),sink);
        check(sink.vertices==24,"twelve original edges");
        check(sink.firstX==16&&sink.firstY==32&&sink.firstZ==50&&sink.secondX==18,"cached coordinates preserve pose transforms");
        check(sink.nx==1&&sink.ny==0&&sink.nz==0,"normal matrix normalization under nonuniform scale");
        check(sink.color==0xff66ffff&&sink.width==2,"packed color and line width preserved");
        poses.last().rotate(new org.joml.Quaternionf().rotateY(0.7F));
        Sink actual=new Sink(), reference=new Sink();
        VisionBatch batch=new VisionBatch(0,0,0,new int[]{3|4<<8|5<<4,0xff66ffff});
        batch.render(poses.last(),actual);
        reference.addVertex(poses.last(),3,4,5).setNormal(poses.last(),1,0,0);
        reference.addVertex(poses.last(),4,4,5);
        check(Math.abs(actual.firstX-reference.firstX)<0.00001F && Math.abs(actual.firstY-reference.firstY)<0.00001F && Math.abs(actual.firstZ-reference.firstZ)<0.00001F,"direct coordinate transform matches default helper under rotation");
        check(Math.abs(actual.nx-reference.nx)<0.00001F && Math.abs(actual.ny-reference.ny)<0.00001F && Math.abs(actual.nz-reference.nz)<0.00001F,"cached axis transforms match default normalized normals");
        var bean=(com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        if(bean.isThreadAllocatedMemorySupported()) {
            bean.setThreadAllocatedMemoryEnabled(true);
            for(int i=0;i<1000;i++) batch.render(poses.last(),actual);
            long id=Thread.currentThread().threadId(), before=bean.getThreadAllocatedBytes(id);
            for(int i=0;i<1000;i++) batch.render(poses.last(),actual);
            long allocated=bean.getThreadAllocatedBytes(id)-before;
            check(allocated<4096,"cached vertex emission must not allocate per vertex");
            System.out.println("Vision cached vertex emission: "+allocated+" allocated bytes for 24000 vertices");
        }
    }
    private static void benchmark() {
        for (int ores : new int[]{0,100,1000,35937}) {
            FakeWorld world = new FakeWorld();
            for(int x=-16;x<=16;x++) for(int y=-16;y<=16;y++) for(int z=-16;z<=16;z++) {
                world.sections.computeIfAbsent(BlockPos.asLong(x >> 4,y >> 4,z >> 4), k -> new FakeSection());
                if(ores>0) { world.put(x,y,z,0xff66ffff); ores--; }
            }
            VisionOreCache cache = new VisionOreCache();
            long start=System.nanoTime(); cache.refresh(world,BlockPos.ZERO,16,true); long cold=System.nanoTime()-start;
            for(int i=0;i<500;i++) cache.refresh(world,BlockPos.ZERO,16,true);
            long[] samples=new long[1000];
            for(int i=0;i<samples.length;i++){start=System.nanoTime();cache.refresh(world,BlockPos.ZERO,16,true);samples[i]=System.nanoTime()-start;}
            Arrays.sort(samples);
            long warmReads=cache.blockReads;
            cache.refresh(world,BlockPos.ZERO,16,true);
            check(cache.blockReads == warmReads,"warm activation scan work");
            System.out.printf("Vision cache ores=%d cold=%.3fms warm median/p95/p99=%.3f/%.3f/%.3fms blockReads=%d%n",count(cache),cold/1e6,samples[500]/1e6,samples[950]/1e6,samples[990]/1e6,cache.blockReads);
        }
    }
    private static String read(String name) throws Exception { return Files.readString(ProjectFiles.of("src/client/java/net/inklinggamer/celestium/client/xray",name)); }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}



