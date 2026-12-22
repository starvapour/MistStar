package cn.miststar;

import cn.miststar.SightwrightShape.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SightwrightRenderer extends EntityRenderer<Sightwright> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/tianyuan_sightwright.png");
    private final Frame[] cache=new Frame[SightwrightShape.WORK+121];
    SightwrightRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=.52f; }
    @Override public ResourceLocation getTextureLocation(Sightwright e) { return SKIN; }

    @Override public void render(Sightwright e,float yaw,float partial,PoseStack ps,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        int k=e.poseIndex(partial);
        Frame mesh=cache[k];
        if (mesh==null) cache[k]=mesh=SightwrightShape.frame(k);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        float scale=e.getScale()/16;
        ps.scale(scale,scale,scale);
        var pose=ps.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var solid=buffers.getBuffer(RenderType.entitySolid(SKIN));
        for (var q:mesh.body()) draw(pose,solid,q,overlay,light);
        var skin=buffers.getBuffer(RenderType.entityTranslucentCull(SKIN));
        for (var q:mesh.skin()) draw(pose,skin,q,overlay,light);
        ps.popPose();
        super.render(e,yaw,partial,ps,buffers,light);
    }
    private static void draw(PoseStack.Pose ps,VertexConsumer out,Face q,int overlay,int light) {
        float u=(q.mat()%4*16+.05f)/64,v=(q.mat()/4*16+.05f)/64;
        float r=u+(q.w()-.1f)/64,b=v+(q.h()-.1f)/64;
        vertex(ps,out,q.a(),q.normal(),u,b,overlay,light);
        vertex(ps,out,q.b(),q.normal(),r,b,overlay,light);
        vertex(ps,out,q.c(),q.normal(),r,v,overlay,light);
        vertex(ps,out,q.d(),q.normal(),u,v,overlay,light);
    }
    private static void vertex(PoseStack.Pose ps,VertexConsumer out,V p,V n,float u,float v,int overlay,int light) {
        out.addVertex(ps,(float)p.x(),(float)p.y(),(float)p.z()).setColor(-1).setUv(u,v)
                .setOverlay(overlay).setLight(light).setNormal(ps,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
