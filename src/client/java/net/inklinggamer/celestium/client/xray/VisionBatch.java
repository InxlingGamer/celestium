package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.AABB;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;

/** Immutable, section-local geometry; identical opaque edges are emitted only once. */
final class VisionBatch implements SubmitNodeCollector.CustomGeometryRenderer {
    private static final float[] EDGES = {
        0,0,0, 1,0,0, 1,0,0, 1,0,1, 1,0,1, 0,0,1, 0,0,1, 0,0,0,
        0,1,0, 1,1,0, 1,1,0, 1,1,1, 1,1,1, 0,1,1, 0,1,1, 0,1,0,
        0,0,0, 0,1,0, 1,0,0, 1,1,0, 1,0,1, 1,1,1, 0,0,1, 0,1,1
    };
    private static final ThreadLocal<org.joml.Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(org.joml.Vector3f::new);
    final int x, y, z;
    final AABB bounds;
    private final int oreCount;
    private final float[] vertices;
    private final int[] colors;
    private final byte[] directions;
    /** The color of each ore, for the ore counter. */
    final int[] oreColors;

    VisionBatch(int x, int y, int z, int[] ores) {
        this.x = x; this.y = y; this.z = z;
        oreCount = ores.length / 2;
        oreColors = new int[oreCount];
        for (int ore = 0; ore < oreCount; ore++) oreColors[ore] = ores[ore * 2 + 1];
        float[] built = new float[oreCount * 72];
        int[] builtColors = new int[oreCount * 12];
        byte[] builtDirections = new byte[oreCount * 12];
        LongOpenHashSet unique = new LongOpenHashSet(oreCount * 12);
        int edges = 0, minX=16,minY=16,minZ=16,maxX=0,maxY=0,maxZ=0;
        for (int ore = 0; ore < oreCount; ore++) {
            int p=ores[ore*2], color=ores[ore*2+1];
            int lx=p&15, ly=(p>>8)&15, lz=(p>>4)&15;
            minX=Math.min(minX,lx);minY=Math.min(minY,ly);minZ=Math.min(minZ,lz);
            maxX=Math.max(maxX,lx+1);maxY=Math.max(maxY,ly+1);maxZ=Math.max(maxZ,lz+1);
            for(int i=0;i<72;i+=6) {
                int axis=EDGES[i]!=EDGES[i+3]?0:EDGES[i+1]!=EDGES[i+4]?1:2;
                int startX=lx+(int)Math.min(EDGES[i],EDGES[i+3]);
                int startY=ly+(int)Math.min(EDGES[i+1],EDGES[i+4]);
                int startZ=lz+(int)Math.min(EDGES[i+2],EDGES[i+5]);
                long key=((long)color & 0xffffffffL)<<17 | startX | startY<<5 | startZ<<10 | axis<<15;
                // Different colors remain distinct. No edge is removed from the visible union of boxes.
                if(!unique.add(key)) continue;
                int offset=edges*6;
                built[offset]=lx+EDGES[i];built[offset+1]=ly+EDGES[i+1];built[offset+2]=lz+EDGES[i+2];
                built[offset+3]=lx+EDGES[i+3];built[offset+4]=ly+EDGES[i+4];built[offset+5]=lz+EDGES[i+5];
                builtColors[edges]=color;
                builtDirections[edges]=(byte)(axis+(EDGES[i+3+axis]<EDGES[i+axis]?3:0));
                edges++;
            }
        }
        vertices=Arrays.copyOf(built,edges*6);colors=Arrays.copyOf(builtColors,edges);directions=Arrays.copyOf(builtDirections,edges);
        bounds=oreCount==0?new AABB(x,y,z,x,y,z):new AABB(x+minX-0.1,y+minY-0.1,z+minZ-0.1,x+maxX+0.1,y+maxY+0.1,z+maxZ+0.1);
    }
    int oreCount() { return oreCount; }
    int edgeCount() { return colors.length; }
    @Override public void render(PoseStack.Pose pose, VertexConsumer consumer) {
        var matrix=pose.pose();var scratch=NORMAL_SCRATCH.get();
        pose.transformNormal(1,0,0,scratch);float xx=scratch.x,xy=scratch.y,xz=scratch.z;
        pose.transformNormal(0,1,0,scratch);float yx=scratch.x,yy=scratch.y,yz=scratch.z;
        pose.transformNormal(0,0,1,scratch);float zx=scratch.x,zy=scratch.y,zz=scratch.z;
        for(int edge=0;edge<colors.length;edge++) {
            int direction=directions[edge],axis=direction%3;float sign=direction<3?1:-1;
            float nx=sign*(axis==0?xx:axis==1?yx:zx),ny=sign*(axis==0?xy:axis==1?yy:zy),nz=sign*(axis==0?xz:axis==1?yz:zz);
            for(int end=0;end<2;end++) {
                int offset=edge*6+end*3;float vx=vertices[offset],vy=vertices[offset+1],vz=vertices[offset+2];
                // Default VertexConsumer pose helpers allocate vectors for every position and normal.
                consumer.addVertex(
                        matrix.m00()*vx+matrix.m10()*vy+matrix.m20()*vz+matrix.m30(),
                        matrix.m01()*vx+matrix.m11()*vy+matrix.m21()*vz+matrix.m31(),
                        matrix.m02()*vx+matrix.m12()*vy+matrix.m22()*vz+matrix.m32())
                        .setColor(colors[edge]).setNormal(nx,ny,nz).setLineWidth(2.0F);
            }
        }
    }
}
