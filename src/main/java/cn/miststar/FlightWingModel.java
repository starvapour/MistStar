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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

final class FlightWingModel {
    private record Piece(ModelPart mesh,int light) {}
    private final List<List<Piece>> joints=new ArrayList<>();
    private final float[] closed,open;
    private final String id;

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
            for(int i=0;i<boxes.length;i++)
                joints.get((int)boxes[i][0]).add(new Piece(root.getChild("p"+i),(int)boxes[i][10]));
        } catch(IOException ex) { throw new UncheckedIOException(ex); }
    }

    private void draw(int joint,PoseStack pose,VertexConsumer out,int light,boolean thrust,boolean charged,float phase) {
        for(var part:joints.get(joint)) {
            float glow=switch(part.light) {
                case 1 -> thrust?1:0;
                case 2,3,4 -> charged?.35f+.65f*Math.max(0,Mth.cos(phase-part.light*1.3f)):0;
                case 5 -> 1;
                default -> 0;
            };
            int packed=glow==0?light:LightTexture.pack(Math.max(LightTexture.block(light),Math.round(15*glow)),LightTexture.sky(light));
            part.mesh.render(pose,out,packed,OverlayTexture.NO_OVERLAY);
        }
    }

    void render(PoseStack pose,VertexConsumer out,int light,AbstractClientPlayer player,ItemStack stack,float t,float spread) {
        boolean star=id.equals(FlightGear.STAR),pulse=id.equals(FlightGear.PULSE);
        boolean thrust=id.equals(FlightGear.JET) && player.isFallFlying() && player.getDeltaMovement().y>.12;
        boolean charged=pulse && EquipmentEnergy.get(stack)>0;
        float phase=t*.24f;
        pose.pushPose();
        pose.translate(0,0,2.32f/16);
        draw(0,pose,out,light,thrust,charged,phase);
        if(star) {
            pose.pushPose();
            pose.translate(0,5.4f/16,5.25f/16);
            pose.mulPose(Axis.ZP.rotation(t*.042f));
            draw(5,pose,out,light,false,false,phase);
            pose.popPose();
        }
        // 前后翼指错开收放，薄膜只随气流抬起，晶翎可独立浮动
        for(int side=-1;side<=1;side+=2) {
            pose.pushPose();
            pose.scale(side,1,1);
            pose.translate(2.65f/16,2.45f/16,(id.equals(FlightGear.JET)?1.8f:2.32f)/16);
            for(int j=0;j<4;j++) {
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
                draw(j+1,pose,out,light,thrust,charged,phase);
                pose.popPose();
            }
            pose.popPose();
        }
        pose.popPose();
    }
}
