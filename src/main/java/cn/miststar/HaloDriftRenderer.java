package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.HaloDriftGeometry.*;

final class HaloDriftRenderer extends EntityRenderer<HaloDrift> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/xiankong_halo.png");
    private final ModelPart[][] dots=new ModelPart[3][2];
    private final Dot p=new Dot();
    HaloDriftRenderer(EntityRendererProvider.Context ctx){
        super(ctx);
        var mesh=new MeshDefinition();
        for(int i=0;i<3;i++)for(int k=0;k<2;k++){
            var cubes=CubeListBuilder.create();
            for(var b:BOXES)if((b.u()==0)==(k==0))
                cubes.texOffs(b.u(),b.v()+8*i).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            mesh.getRoot().addOrReplaceChild("p"+i+k,cubes,PartPose.ZERO);
        }
        var root=LayerDefinition.create(mesh,32,32).bakeRoot();
        for(int i=0;i<3;i++)for(int k=0;k<2;k++)dots[i][k]=root.getChild("p"+i+k);
    }
    @Override public ResourceLocation getTextureLocation(HaloDrift mob){return SKIN;}
    @Override public void render(HaloDrift mob,float yaw,float t,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        boolean near=!mob.isAddedToLevel() || entityRenderDispatcher.distanceToSqr(mob)<144;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float scale=mob.getScale();
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.scale(scale,scale,scale);
        for(int i=0;i<COUNT;i++){
            sample(p,i,mob.tickCount+t,mob.open(t),mob.curl(t));
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(Axis.YP.rotation(p.yaw));
            pose.mulPose(Axis.XP.rotation(p.pitch));
            float s=p.scale*16;
            pose.scale(s,-s,s);
            int core=LightTexture.pack(Math.max(LightTexture.block(light),p.light),LightTexture.sky(light));
            dots[p.hue][0].render(pose,out,core,overlay);
            if(near)dots[p.hue][1].render(pose,out,light,overlay);
            pose.popPose();
        }
        pose.popPose();
        super.render(mob,yaw,t,pose,buffers,light);
    }
}
