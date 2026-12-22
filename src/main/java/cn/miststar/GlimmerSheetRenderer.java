package cn.miststar;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.GlimmerSheetShape.*;

final class GlimmerSheetRenderer extends EntityRenderer<GlimmerSheet> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/glimmer_sheet_folk.png");
    private final Map<Integer,List<Quad>> poses=new HashMap<>();
    GlimmerSheetRenderer(EntityRendererProvider.Context context) { super(context);shadowRadius=.14f; }
    @Override public ResourceLocation getTextureLocation(GlimmerSheet e) { return SKIN; }

    @Override public void render(GlimmerSheet e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        int fold=e.fold(),signal=e.signal();
        int phase=fold==0 || fold==GlimmerSheet.CLOSED?(e.tickCount/3)&7:0;
        var model=poses.computeIfAbsent(fold*8+phase,k->GlimmerSheetShape.pose(fold,phase));
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var buffer=buffers.getBuffer(RenderType.entityTranslucentCull(SKIN));
        for (var q:model) {
            // 仅调节薄膜原有晶点对比度，不提升环境亮度
            int tone=q.band()==0?255:signal==q.band() && (light&0x00f000f0)!=0?255:255-q.weight()*2/3;
            draw(stack.last(),buffer,q,0xff000000|tone*0x10101,light,overlay);
        }
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }

    private static void draw(PoseStack.Pose pose,VertexConsumer out,Quad q,int tint,int light,int overlay) {
        V a=q.a(),b=q.b(),c=q.c(),d=q.d();
        double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z(),X=d.x()-a.x(),Y=d.y()-a.y(),Z=d.z()-a.z();
        double i=y*Z-z*Y,j=z*X-x*Z,k=x*Y-y*X;
        double len=Math.sqrt(i*i+j*j+k*k);
        if (len<1e-8) return;
        for(int n=0;n<4;n++) {
            var p=n==0?a:n==1?b:n==2?c:d;
            out.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(tint)
                    .setUv(n==0 || n==3?q.u():q.endU(),n<2?q.v():q.endV()).setOverlay(overlay).setLight(light)
                    .setNormal(pose,(float)(i/len),(float)(j/len),(float)(k/len));
        }
    }
}
