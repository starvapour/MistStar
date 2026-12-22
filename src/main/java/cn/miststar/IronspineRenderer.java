package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class IronspineRenderer extends EntityRenderer<Ironspine> {
    private static final ResourceLocation SUIT=ResourceLocation.parse("miststar:textures/entity/ironspine.png");
    IronspineRenderer(EntityRendererProvider.Context context) {super(context);shadowRadius=.79f;}
    @Override public ResourceLocation getTextureLocation(Ironspine guest) {return SUIT;}
    private static void vertex(VertexConsumer out,PoseStack.Pose p,int light,int overlay,IronspineShape.P n,
                               IronspineShape.P q,double u,double v) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z()).setColor(-1).setUv((float)u/128,(float)v/48)
                .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    @Override public void render(Ironspine e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        pose.pushPose();
        boolean locked=!e.study() && (e.mode()==Ironspine.SIGNAL || e.mode()==Ironspine.RELEASED);
        pose.mulPose(Axis.YP.rotationDegrees(locked?-e.bearing():-yaw));
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SUIT));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        double stride=e.study()?0:Math.min(1,e.walkAnimation.speed(partial)*9.5);
        double t=e.elapsed()+partial;
        if(e.study() && e.mode()==Ironspine.TRANSLATE)t=52;
        IronspineShape.emit(e.mode(),e.side(),t,e.tickCount+partial,e.walkAnimation.position(partial)*2.3,stride,
            (glow,a,b,c,d,u,v,U,V)->{
                int value=glow==0?light:LightTexture.pack(Math.max(LightTexture.block(light),glow),LightTexture.sky(light));
                var n=b.minus(a).cross(d.minus(a)).unit();
                vertex(out,p,value,overlay,n,a,u,V);
                vertex(out,p,value,overlay,n,b,U,V);
                vertex(out,p,value,overlay,n,c,U,v);
                vertex(out,p,value,overlay,n,d,u,v);
            });
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
