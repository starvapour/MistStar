package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.OriginSporeGeometry.*;

final class OriginSporeRenderer extends EntityRenderer<OriginSpore> {
    static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/origin_spore_drifting_cloud.png");
    private static final int STEPS=36;
    private static final List<List<Panel>> CACHE=new ArrayList<>();
    static{
        for(int k=0;k<3;k++)for(int i=0;i<STEPS;i++)CACHE.add(pose(i/(double)STEPS,k==1?1:0,k==2?1:0,false));
    }
    OriginSporeRenderer(EntityRendererProvider.Context ctx){super(ctx);}
    @Override public ResourceLocation getTextureLocation(OriginSpore m){return SKIN;}
    @Override public void render(OriginSpore m,float yaw,float t,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        var out=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
        float scale=m.getScale();
        pose.pushPose();pose.translate(0,m.getBbHeight()*.5,0);
        pose.scale(scale,scale,scale);
        pose.mulPose(Axis.YP.rotationDegrees(-m.face().toYRot()));
        var matrix=pose.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        int index=(m.tickCount/2)%STEPS;
        var cloud=CACHE.get(index);
        var knots=CACHE.get(STEPS+index);
        var comb=CACHE.get(STEPS*2+index);
        float open=m.comb(t),hold=m.knot(t)*(1-open),base=1-open-hold;
        boolean thin=m.mode()==OriginSpore.THIN;
        for(int i=0;i<cloud.size();i++){
            if(thin && i>=65)break;
            var p=cloud.get(i);var q=knots.get(i);var r=comb.get(i);
            int color=thin?0x99ffffff:0xffffffff;
            for(int j=0;j<4;j++){
                var a=p.point(j);var b=q.point(j);var c=r.point(j);
                out.addVertex(matrix,(float)(a.x()*base+b.x()*hold+c.x()*open),
                        (float)(a.y()*base+b.y()*hold+c.y()*open),(float)(a.z()*base+b.z()*hold+c.z()*open))
                        .setColor(color).setUv(p.texU(j),p.texV(j)).setOverlay(overlay)
                        .setLight(light).setNormal(matrix,0,1,0);
            }
        }
        pose.popPose();
        super.render(m,yaw,t,pose,buffers,light);
    }
}
