package cn.miststar;

import cn.miststar.RingeyeShape.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

/** 模型面朝 +Z，观察、贴附与闭眼共用同一比例，动作帧按相位复用。 */
final class RingeyeRenderer extends EntityRenderer<Ringeye> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/tianyuan_ringeye_folk.png");
    private record Plane(Face face,V normal) {}
    private final Map<Integer,List<Plane>> poses=new HashMap<>();
    RingeyeRenderer(EntityRendererProvider.Context context) { super(context);shadowRadius=.47f; }
    @Override public ResourceLocation getTextureLocation(Ringeye e) { return SKIN; }

    @Override public void render(Ringeye e,float yaw,float partial,PoseStack ps,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        int mode=e.load();
        boolean walking=e.walkAnimation.speed(partial)>.045f;
        double cycle=walking?e.walkAnimation.position(partial)*.42:(e.tickCount+partial)*.028;
        int phase=Math.floorMod((int)Math.floor(cycle*16),16);
        var mesh=poses.computeIfAbsent((mode*2+(walking?1:0))*16+phase,
                k->RingeyeShape.frame(phase/16.,walking,mode).solid().stream().map(f->new Plane(f,f.normal())).toList());
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        float scale=e.getScale()/16;
        ps.scale(scale,scale,scale);
        var pose=ps.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var out=buffers.getBuffer(RenderType.entitySolid(SKIN));
        for (var plane:mesh) {
            var q=plane.face();
            var n=plane.normal();
            float l=.5f/16,h=(q.span()-.5f)/16;
            float shift=q.span()==8?.5f:0;
            vertex(pose,out,q.a(),n,q.argb(),l+shift,l,overlay,light);
            vertex(pose,out,q.b(),n,q.argb(),h+shift,l,overlay,light);
            vertex(pose,out,q.c(),n,q.argb(),h+shift,h,overlay,light);
            vertex(pose,out,q.d(),n,q.argb(),l+shift,h,overlay,light);
        }
        ps.popPose();
        super.render(e,yaw,partial,ps,buffers,light);
    }

    private static void vertex(PoseStack.Pose ps,VertexConsumer out,V p,V n,int color,float u,float v,int overlay,int light) {
        out.addVertex(ps,(float)p.x(),(float)p.y(),(float)p.z()).setColor(color).setUv(u,v)
                .setOverlay(overlay).setLight(light).setNormal(ps,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
