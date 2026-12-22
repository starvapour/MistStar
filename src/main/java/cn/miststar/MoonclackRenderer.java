package cn.miststar;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.MoonclackGeometry.V;
import cn.miststar.MoonclackCase.Face;

final class MoonclackRenderer extends EntityRenderer<Moonclack> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/moonclack_species.png");
    private static final ResourceLocation METAL=ResourceLocation.parse("miststar:textures/entity/moonclack_case.png");
    private final Map<Integer,List<Face>> cases=new HashMap<>();
    private final LinkedHashMap<Integer,List<Face>> motions=new LinkedHashMap<>(32,.75f,true);
    MoonclackRenderer(EntityRendererProvider.Context context) {super(context);shadowRadius=.54f;}
    @Override public ResourceLocation getTextureLocation(Moonclack m) {return SKIN;}
    @Override public void render(Moonclack m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if(m.isInvisible())return;
        int phase=(m.tickCount/3)&31,state=m.state();
        boolean detail=m.detail();
        int signature=state*32+phase+(detail?128:0);
        var body=motions.computeIfAbsent(signature,k->MoonclackCase.body(phase,state,detail));
        if (motions.size()>40) motions.remove(motions.keySet().iterator().next());
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        stack.pushPose();
        stack.scale(m.getScale(),m.getScale(),m.getScale());
        var request=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        for(var f:body)draw(stack.last(),request,f,light,overlay);
        if (!detail) {
            var shell=cases.computeIfAbsent(state,MoonclackCase::shell);
            request=buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
            for(var f:shell)if(f.layer()==1)draw(stack.last(),request,f,light,overlay);
            request=buffers.getBuffer(RenderType.entityTranslucent(METAL));
            for(var f:shell)if(f.layer()==2)draw(stack.last(),request,f,light,overlay);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,Face q,int light,int overlay) {
        V a=q.a(),b=q.b(),d=q.d();
        double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z(),X=d.x()-a.x(),Y=d.y()-a.y(),Z=d.z()-a.z();
        double i=y*Z-z*Y,j=z*X-x*Z,k=x*Y-y*X;
        double len=Math.sqrt(i*i+j*j+k*k);
        for(int n=0;n<4;n++) {
            var p=n==0?a:n==1?b:n==2?q.c():d;
            boolean across=n==1 || n==2;
            float u=q.layer()==0?(n<2?q.u():q.U()):(across?q.U():q.u());
            float v=q.layer()==0?(across?q.end():q.v()):(n<2?q.v():q.end());
            out.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(-1).setUv(u,v)
                    .setOverlay(overlay).setLight(light).setNormal(pose,(float)(i/len),(float)(j/len),(float)(k/len));
        }
    }
}
