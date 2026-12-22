package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.LightTexture;
import static cn.miststar.ShimmerMoteColonyGeometry.*;

final class ShimmerMoteColonyParts {
    private final ModelPart[][] baked=new ModelPart[3][4];
    private final Mote m=new Mote();

    ShimmerMoteColonyParts(){
        var mesh=new MeshDefinition();
        for(int i=0;i<3;i++)for(int k=0;k<4;k++){
            var cubes=CubeListBuilder.create();
            for(var b:BOXES)if(b.part()==k)cubes.texOffs(b.u(),b.v()+i*16).mirror(k==RIGHT)
                    .addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var hinge=k<LEFT?PartPose.ZERO:PartPose.offset(k==LEFT?HINGE:-HINGE,-1.20f,0);
            mesh.getRoot().addOrReplaceChild("part"+i+k,cubes,hinge);
        }
        var root=LayerDefinition.create(mesh,64,64).bakeRoot();
        for(int i=0;i<3;i++)for(int k=0;k<4;k++)baked[i][k]=root.getChild("part"+i+k);
    }
    void draw(PoseStack pose,VertexConsumer out,float age,float spread,int light,int overlay,boolean lit,double distance){
        for(int i=0;i<COUNT;i++){
            sample(m,i,age,spread);
            var parts=baked[m.hue];
            pose.pushPose();
            pose.translate(m.x,m.y,m.z);
            pose.mulPose(Axis.YP.rotation(m.yaw));
            pose.mulPose(Axis.XP.rotation(m.pitch));
            float s=m.scale*16;
            pose.scale(s,-s,s);
            if(distance<12*12){
                parts[THORAX].render(pose,out,light,overlay);
                parts[LEFT].zRot=m.flap;
                parts[RIGHT].zRot=-m.flap;
                parts[LEFT].render(pose,out,light,overlay);
                parts[RIGHT].render(pose,out,light,overlay);
            }
            int local=lit?LightTexture.pack(Math.max(LightTexture.block(light),m.light),LightTexture.sky(light)):light;
            parts[ABDOMEN].render(pose,out,local,overlay);
            pose.popPose();
        }
    }
}
