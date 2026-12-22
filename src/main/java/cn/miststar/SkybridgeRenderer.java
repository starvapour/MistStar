package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import cn.miststar.SkybridgeShape.*;

final class SkybridgeRenderer extends EntityRenderer<SkybridgeFlyer> {
    private static ResourceLocation texture(String name) { return ResourceLocation.parse("miststar:textures/entity/"+name+".png"); }
    private static final ResourceLocation WEAVER=texture(SkybridgeFlyer.WEAVER),GLIDER=texture(SkybridgeFlyer.GLIDER),
            TRACE=texture("cloud_weaver_comb_trace"),WAVE=texture("cloud_weaver_film");
    private final LinkedHashMap<Integer,List<Quad>> cache=new LinkedHashMap<>(16,.75f,true);
    SkybridgeRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(SkybridgeFlyer e) { return e.weaving()?WEAVER:GLIDER; }
    @Override public void render(SkybridgeFlyer e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        boolean view=!e.isAddedToLevel();
        boolean revealed=!e.weaving() || (view?!e.studyHidden():entityRenderDispatcher.camera.getEntity() instanceof Player p
                && p.distanceToSqr(e)<=16*16 && p.isHolding(Wildlife.get(SkybridgeFlyer.FILM)) && p.hasLineOfSight(e));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        if (revealed) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
            stack.scale(e.getScale(),e.getScale(),e.getScale());
            int phase=e.tickCount&63,fold=e.sweep(),key=phase+fold*64+(e.weaving()?640:0);
            var body=cache.computeIfAbsent(key,a->SkybridgeShape.pose(e.weaving(),phase,fold));
            if (cache.size()>72) cache.remove(cache.keySet().iterator().next());
            var sink=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(e)));
            for(var q:body) quad(stack.last(),sink,q.a(),q.b(),q.c(),q.d(),q.u(),q.v(),q.U(),q.V(),-1,light,overlay);
            stack.popPose();
        }
        boolean slowed=e.mode()==SkybridgeFlyer.SLOWED;
        if ((e.weaving() && (!view || e.studyHidden() || e.mode()==SkybridgeFlyer.SPIRAL) || slowed) && e.isAlive()) {
            VertexConsumer[] passes={null,null};
            SkybridgeWake.draw(t->{
                Vec3 p=e.trail(t,partial);
                return p==null?null:new V(p.x,p.y,p.z);
            },e.tickCount+partial,e.mode()==SkybridgeFlyer.SPIRAL,slowed,(comb,a,b,c,d,u,v,U,end,color)->{
                int i=comb?0:1;
                if (passes[i]==null) passes[i]=buffers.getBuffer(RenderType.entityTranslucent(comb?TRACE:WAVE));
                quad(stack.last(),passes[i],a,b,c,d,u,v,U,end,color,light,overlay);
            });
        }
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
