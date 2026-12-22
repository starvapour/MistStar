package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import cn.miststar.MistFenShape.*;

final class MistFenRenderer extends EntityRenderer<MistFen> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/living_mist_fen.png");
    private final LinkedHashMap<Integer,List<Quad>> cache=new LinkedHashMap<>(32,.75f,true);
    MistFenRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(MistFen e){return BODY;}
    @Override public void render(MistFen e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible())return;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        boolean mask=e.mask();
        int mode=e.mode();
        int phase=switch(mode) {
            case MistFen.WALK -> e.isAddedToLevel()?(int)(e.walkAnimation.position(partial)*4.8f)&31:7;
            case MistFen.CLASH -> e.isAddedToLevel()?e.tickCount&31:0;
            case MistFen.PAUSE -> 0;
            default -> (e.tickCount>>1)&31;
        };
        var model=cache.computeIfAbsent(phase+mode*32+(mask?160:0),n->MistFenShape.pose(phase,mask,mode));
        if(cache.size()>72)cache.remove(cache.keySet().iterator().next());
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var solid=buffers.getBuffer(RenderType.entityCutoutNoCull(BODY));
        for(var q:model) if(!q.vapor())quad(stack.last(),solid,q.a(),q.b(),q.c(),q.d(),q.u(),q.v(),q.U(),q.V(),-1,light,overlay);
        if (!e.isAddedToLevel() || mode==MistFen.LOOSE || entityRenderDispatcher.camera.getPosition().distanceToSqr(e.position())<48*48) {
            var fog=buffers.getBuffer(RenderType.entityTranslucent(BODY));
            for(var q:model) if(q.vapor())quad(stack.last(),fog,q.a(),q.b(),q.c(),q.d(),q.u(),q.v(),q.U(),q.V(),-1,light,overlay);
        }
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
