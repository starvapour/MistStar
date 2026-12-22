package cn.miststar;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.MillenniumBiShape.*;

final class MillenniumBiRenderer extends EntityRenderer<MillenniumBi> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/millennium_bi.png");
    private final LinkedHashMap<Integer,List<Face>> poses=new LinkedHashMap<>(32,.75f,true);
    MillenniumBiRenderer(EntityRendererProvider.Context context) { super(context);shadowRadius=.14f; }
    @Override public ResourceLocation getTextureLocation(MillenniumBi e) { return SKIN; }

    @Override public void render(MillenniumBi e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        int phase=e.phase(),bow=e.bow();
        var model=poses.computeIfAbsent(bow*16+phase,k->MillenniumBiShape.pose(phase,bow));
        if (poses.size()>32) poses.remove(poses.keySet().iterator().next());
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        stack.translate(0,MillenniumBi.LIFT,0);
        var buffer=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        for(var q:model) draw(stack.last(),buffer,q,-1,light,overlay);
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }

    private static void draw(PoseStack.Pose pose,VertexConsumer out,Face q,int tint,int light,int overlay) {
        V a=q.a(),b=q.b(),c=q.c(),d=q.d();
        double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z(),X=d.x()-a.x(),Y=d.y()-a.y(),Z=d.z()-a.z();
        double i=y*Z-z*Y,j=z*X-x*Z,k=x*Y-y*X;
        double len=Math.sqrt(i*i+j*j+k*k);
        if (len<1e-8) return;
        for(int n=0;n<4;n++) {
            var p=n==0?a:n==1?b:n==2?c:d;
            out.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(tint)
                    .setUv(n==0 || n==3?q.u():q.U(),n<2?q.v():q.end()).setOverlay(overlay).setLight(light)
                    .setNormal(pose,(float)(i/len),(float)(j/len),(float)(k/len));
        }
    }
}
