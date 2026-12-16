package net.inklinggamer.celestium.client.xray;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.ArrayList;
import org.joml.Vector3f;

/** Previous renderer's per-frame list copy, box construction and normal normalization, for comparison only. */
final class VisionReferenceRenderer {
    static boolean active;
    static List<OreOutlineEntry> entries=List.of();
    private static RenderType type;
    private static final float[] EDGES={
        0,0,0,1,0,0, 1,0,0,1,0,1, 1,0,1,0,0,1, 0,0,1,0,0,0,
        0,1,0,1,1,0, 1,1,0,1,1,1, 1,1,1,0,1,1, 0,1,1,0,1,0,
        0,0,0,0,1,0, 1,0,0,1,1,0, 1,0,1,1,1,1, 0,0,1,0,1,1};
    static void capture(Minecraft client) {
        List<OreOutlineEntry> found=new ArrayList<>();
        BlockPos origin=client.player.blockPosition();
        for(int x=origin.getX()-16;x<=origin.getX()+16;x++)for(int y=origin.getY()-16;y<=origin.getY()+16;y++)for(int z=origin.getZ()-16;z<=origin.getZ()+16;z++){
            if(y<client.level.getMinY()||y>client.level.getMaxY()||!client.level.hasChunk(x>>4,z>>4))continue;
            BlockPos pos=new BlockPos(x,y,z);
            OreColor color=CelestiumOrePalette.getColor(client.level.getBlockState(pos).getBlock());
            if(color!=null)found.add(new OreOutlineEntry(pos,color));
        }
        entries=found;
    }
    static void render(PoseStack stack,Vec3 camera,SubmitNodeCollector collector){
        if(!active||entries.isEmpty()||CelestiumXrayIrisCompat.isShadowPass())return;
        if(type==null)type=GameVersion.visionLines("vision_reference");
        List<OreOutlineEntry> snapshot=List.copyOf(entries);
        stack.pushPose();stack.translate(-camera.x,-camera.y,-camera.z);
        collector.submitCustomGeometry(stack,type,(pose,consumer)->{
            for(OreOutlineEntry ore:snapshot){
                for(int i=0;i<72;i+=6){
                    float x=ore.pos().getX(),y=ore.pos().getY(),z=ore.pos().getZ();
                    Vector3f normal=new Vector3f(EDGES[i+3]-EDGES[i],EDGES[i+4]-EDGES[i+1],EDGES[i+5]-EDGES[i+2]).normalize();
                    vertex(pose,consumer,x+EDGES[i],y+EDGES[i+1],z+EDGES[i+2],ore.color(),normal);
                    vertex(pose,consumer,x+EDGES[i+3],y+EDGES[i+4],z+EDGES[i+5],ore.color(),normal);
                }
            }
        });stack.popPose();
    }
    private static void vertex(PoseStack.Pose pose,VertexConsumer consumer,float x,float y,float z,OreColor color,Vector3f normal){
        consumer.addVertex(pose,x,y,z).setColor(color.red(),color.green(),color.blue(),255).setNormal(pose,normal).setLineWidth(2.0F);
    }
}
