package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import cn.miststar.AzureCrownRunnerGeometry.Scene;

final class AzureRunnerRenderer extends EntityRenderer<AzureRunner> {
    private static final ResourceLocation FUR=ResourceLocation.parse("miststar:textures/entity/azure_crown_runner.png");
    AzureRunnerRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.115f;}
    @Override public ResourceLocation getTextureLocation(AzureRunner mob){return FUR;}
    @Override public void render(AzureRunner mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        var buf=buffers.getBuffer(RenderType.entityCutoutNoCull(FUR));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float age=mob.tickCount+partial;
        boolean preview=mob.display;
        Scene scene=preview || mob.touchdown>0 || !mob.onGround()?Scene.LAND:
                mob.getDeltaMovement().horizontalDistanceSqr()>.002?Scene.RUN:Scene.CREST;
        float t=scene==Scene.LAND?(preview?.79f:!mob.onGround()?0:Mth.clamp((8-mob.touchdown+partial)/8,0,1)):
                scene==Scene.RUN?(age%7)/7:(age%43)/43;
        AzureRig.draw(scene,t,mob.young(),(a,b,c,d,u,v,w,h,floor)->{
            // The review winding is Y-down. Reverse the cross product when drawing Y-up.
            var n=new Vector3f(c.x()-a.x(),c.y()-a.y(),c.z()-a.z()).cross(b.x()-a.x(),b.y()-a.y(),b.z()-a.z()).normalize();
            vertex(buf,p,a,u,v,floor,n,light,overlay);
            vertex(buf,p,b,u,v+h,floor,n,light,overlay);
            vertex(buf,p,c,u+w,v+h,floor,n,light,overlay);
            vertex(buf,p,d,u+w,v,floor,n,light,overlay);
        });
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
    private static void vertex(VertexConsumer buf,PoseStack.Pose p,AzureRig.V a,int u,int v,float floor,Vector3f n,int light,int overlay){
        buf.addVertex(p,a.x(),a.y()-floor,a.z()).setColor(255,255,255,255).setUv(u/256f,v/256f)
                .setOverlay(overlay).setLight(light).setNormal(p,n.x,n.y,n.z);
    }
}
