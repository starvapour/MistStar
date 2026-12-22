package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class RosebandKitMesh extends EntityRenderer<RosebandKit> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/roseband_kit.png");
    RosebandKitMesh(EntityRendererProvider.Context c){super(c);shadowRadius=.18f;}
    @Override public ResourceLocation getTextureLocation(RosebandKit m){return SKIN;}
    @Override public void render(RosebandKit m,float yaw,float t,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        var rig=RosebandKitGeometry.sample(m.tilt(t),m.lift(t),m.wag(t),m.reach(t));
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        pose.pushPose();
        float k=m.getScale();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(t,m.yBodyRotO,m.yBodyRot)));
        if(!m.isAddedToLevel())pose.translate(0,m.lift(t)*.15,0);
        pose.scale(k,k,k);
        var p=pose.last();int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        for(var face:rig){
            var n=face.b().sub(face.a()).cross(face.c().sub(face.a())).unit();
            for(int i=0;i<4;i++){
                var v=switch(i){case 0->face.a();case 1->face.b();case 2->face.c();default->face.d();};
                out.addVertex(p,(float)v.x(),(float)v.y(),(float)v.z()).setColor(255,255,255,255)
                        .setUv((face.u()+(i>=2?face.w():0))/128f,(face.v()+(i==0||i==3?face.h():0))/128f)
                        .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
            }
        }
        pose.popPose();super.render(m,yaw,t,pose,buffers,light);
    }
}
