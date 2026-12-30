package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

final class FlightWingModel {
    private record Piece(ModelPart.Cube cube,float x,float y,float z,Quaternionf rotation,int light) {}
    private final List<List<Piece>> joints=new ArrayList<>();
    private final float[] closed,open;
    private final String id;
    private final int[] color=new int[13], lighting=new int[13];

    FlightWingModel(String id,float[] closed,float[] open) {
        this.id=id;
        this.closed=closed;
        this.open=open;
        var mesh=new MeshDefinition();
        for(int i=0;i<=5;i++) joints.add(new ArrayList<>());
        String path="/assets/miststar/flight/"+id+".json";
        // 图集坐标与方块尺寸同源，全部六面都使用原版长方体 UV 布局
        try(var in=new InputStreamReader(FlightWingModel.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
            var boxes=new Gson().fromJson(in,float[][].class);
            for(int i=0;i<boxes.length;i++) {
                var b=boxes[i];
                float w=b[4],h=b[5],d=b[6];
                var pose=PartPose.offsetAndRotation(b[1],b[2],b[3],b[8]*Mth.DEG_TO_RAD,b[9]*Mth.DEG_TO_RAD,b[7]*Mth.DEG_TO_RAD);
                mesh.getRoot().addOrReplaceChild("p"+i,CubeListBuilder.create().texOffs((int)b[11],(int)b[12])
                        .addBox(-w/2,-h/2,-d/2,w,h,d),pose);
            }
            var root=LayerDefinition.create(mesh,128,128).bakeRoot();
            var stack=new PoseStack();
            for(int i=0;i<boxes.length;i++) {
                var part=root.getChild("p"+i);
                var joint=joints.get((int)boxes[i][0]);
                int light=(int)boxes[i][10];
                var rotation=part.xRot==0 && part.yRot==0 && part.zRot==0?null:
                        new Quaternionf().rotationZYX(part.zRot,part.yRot,part.xRot);
                part.visit(stack,(pose,name,index,cube)->joint.add(new Piece(cube,part.x/16,part.y/16,part.z/16,rotation,light)));
            }
        } catch(IOException ex) { throw new UncheckedIOException(ex); }
    }

    private void illuminate(int index,int light,float brightness,int tint) {
        lighting[index]=LightTexture.pack(Math.max(LightTexture.block(light),Math.round(15*brightness)),LightTexture.sky(light));
        color[index]=tint;
    }

    // 同一段脉络共享光照和顶点色，让阳光下也能看清光从翼根传向翼尖
    private void lightWings(int light,boolean thrust,boolean charged,float t) {
        lighting[0]=light;
        color[0]=-1;
        if (id.equals(FlightGear.JET)) illuminate(1,light,thrust?1:0,thrust?-1:0xff783128);
        if (id.equals(FlightGear.PULSE)) {
            for(int i=2;i<=4;i++) {
                float pulse=.5f+.5f*Mth.cos(t*.24f-(i-2)*1.3f);
                int v=Math.round(116+139*pulse);
                illuminate(i,light,charged?.4f+.6f*pulse:0,charged?0xff000000|v<<16|v<<8|255:0xff384a58);
            }
        }
        if (id.equals(FlightGear.STAR)) {
            illuminate(5,light,1,-1);
            for(int i=6;i<=12;i++) {
                float pulse=.5f+.5f*Mth.cos(t*.17f-(i-6)*.69f);
                pulse*=pulse;
                int red=Math.round(115+140*pulse),green=Math.round(92+163*pulse);
                illuminate(i,light,.6f+.4f*pulse,0xff0000ff|red<<16|green<<8);
            }
        }
    }

    private void draw(int joint,PoseStack pose,VertexConsumer out) {
        var pieces=joints.get(joint);
        if (pieces.isEmpty()) return;
        // 同一翼指内都是固定叶片，复制一次保留父级法线标记，逐片按原版的平移、旋转顺序复位
        var parent=pose.last();
        var local=parent.copy();
        for(int i=0;i<pieces.size();i++) {
            var part=pieces.get(i);
            local.pose().set(parent.pose()).translate(part.x,part.y,part.z);
            local.normal().set(parent.normal());
            if (part.rotation!=null) {
                local.pose().rotate(part.rotation);
                local.normal().rotate(part.rotation);
            }
            part.cube.compile(local,out,lighting[part.light],OverlayTexture.NO_OVERLAY,color[part.light]);
        }
    }

    void render(PoseStack pose,VertexConsumer out,MultiBufferSource buffers,int light,AbstractClientPlayer player,
                ItemStack stack,float t,float spread) {
        boolean star=id.equals(FlightGear.STAR),pulse=id.equals(FlightGear.PULSE);
        boolean thrust=id.equals(FlightGear.JET) && player.isFallFlying() && player.getDeltaMovement().y>.12;
        boolean charged=pulse && EquipmentEnergy.get(stack)>0;
        lightWings(light,thrust,charged,t);
        pose.pushPose();
        pose.translate(0,0,2.32f/16);
        draw(0,pose,out);
        if(star) {
            pose.pushPose();
            pose.translate(0,5.4f/16,5.25f/16);
            pose.mulPose(Axis.ZP.rotation(t*.042f));
            draw(5,pose,out);
            pose.popPose();
        }
        // 先画完全部实体再切换发光材质，避免折翼时光丝透过前排晶翎
        vanes(pose,out,null,t,spread,charged);
        if (star && spread>0) vanes(pose,null,buffers,t,spread,charged);
        pose.popPose();
    }

    private void vanes(PoseStack pose,VertexConsumer out,MultiBufferSource filaments,float t,float spread,boolean charged) {
        boolean star=id.equals(FlightGear.STAR),pulse=id.equals(FlightGear.PULSE);
        float phase=t*.24f;
        // 前后翼指错开收放，薄膜只随气流抬起，晶翎可独立浮动
        for(int side=-1;side<=1;side+=2) {
            pose.pushPose();
            pose.scale(side,1,1);
            pose.translate(2.65f/16,2.45f/16,(id.equals(FlightGear.JET)?1.8f:2.32f)/16);
            for(int j=0;j<4;j+=filaments==null?1:2) {
                float opening=Mth.clamp(spread*1.24f-j*.08f,0,1);
                float wave=Mth.sin(t*(star?.083f:.135f)-j*.61f);
                float roll=Mth.lerp(opening,closed[j],open[j]);
                float sway=star?1.4f:pulse && charged?.85f:.36f*spread;
                if (j>=2 && pulse && charged) roll+=Mth.sin(phase)*1.15f;
                pose.pushPose();
                if(star) pose.translate(.03f+.022f*wave,.02f*wave,0);
                pose.mulPose(Axis.ZP.rotationDegrees(roll+wave*sway));
                pose.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(opening,12,star?5:8)+wave*sway));
                pose.mulPose(Axis.XP.rotationDegrees((j-1.5f)*(pulse?5:3)));
                if (filaments==null) draw(j+1,pose,out);
                else VeinEmission.wing(pose,filaments,t,spread,j==0);
                pose.popPose();
            }
            pose.popPose();
        }
    }
}
