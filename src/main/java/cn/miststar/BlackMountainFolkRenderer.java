package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class BlackMountainFolkRenderer extends EntityRenderer<BlackMountainFolk> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/black_mountain_folk.png");
    BlackMountainFolkRenderer(EntityRendererProvider.Context context) {super(context);shadowRadius=.52f;}
    @Override public ResourceLocation getTextureLocation(BlackMountainFolk guest) {return SKIN;}
    private static void vertex(VertexConsumer out,PoseStack.Pose p,int light,int overlay,BlackMountainShape.P n,
                               BlackMountainShape.P q,double u,double v) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z()).setColor(-1).setUv((float)u/128,(float)v/48)
                .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    @Override public void render(BlackMountainFolk e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        double stride=e.study()?0:Math.min(1,e.walkAnimation.speed(partial)*6.2);
        double t=e.study()?(e.mode()==BlackMountainFolk.MEAL?33:37):e.elapsed()+partial;
        BlackMountainShape.emit(e.mode(),t,e.tickCount+partial,e.walkAnimation.position(partial)*3.1,stride,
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
