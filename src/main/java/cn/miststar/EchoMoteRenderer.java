package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import cn.miststar.EchoMoteShape.*;

final class EchoMoteRenderer extends EntityRenderer<EchoMote> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/stellar_echo_mote.png");
    private final LinkedHashMap<Integer,List<Quad>> cache=new LinkedHashMap<>(32,.75f,true);
    EchoMoteRenderer(EntityRendererProvider.Context c) {super(c);shadowRadius=.11f;}
    @Override public ResourceLocation getTextureLocation(EchoMote e) {return BODY;}
    @Override public void render(EchoMote e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible())return;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        int phase=e.tickCount&63,open=e.opening();
        var model=cache.computeIfAbsent(phase+open*64,x->EchoMoteShape.pose(phase,open));
        if(cache.size()>80)cache.remove(cache.keySet().iterator().next());
        var sink=buffers.getBuffer(RenderType.entityCutoutNoCull(BODY));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        for(var q:model)quad(stack.last(),sink,q.a(),q.b(),q.c(),q.d(),q.u(),q.v(),q.U(),q.V(),-1,light,overlay);
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
    private static void quad(PoseStack.Pose pose,VertexConsumer out,V a,V b,V c,V d,float u,float v,float U,float end,int argb,int light,int overlay) {
        double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z(),X=d.x()-a.x(),Y=d.y()-a.y(),Z=d.z()-a.z();
        double i=y*Z-z*Y,j=z*X-x*Z,k=x*Y-y*X;
        double len=Math.sqrt(i*i+j*j+k*k);
        if (len<1e-8) return;
        for(int n=0;n<4;n++) {
            var p=n==0?a:n==1?b:n==2?c:d;
            out.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(argb).setUv(n==0||n==3?u:U,n<2?v:end)
                .setOverlay(overlay).setLight(light).setNormal(pose,(float)(i/len),(float)(j/len),(float)(k/len));
        }
    }
}
