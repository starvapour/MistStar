package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.DragonbirdGeometry.*;

final class DragonbirdRenderer extends EntityRenderer<Dragonbird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/crimson_ring_dragonbird.png");
    private static final int PERIOD=16;
    private static final List<List<Face>> FRAMES=java.util.stream.IntStream.range(0,PERIOD*7)
            .mapToObj(i->frame(Math.max(0,i/PERIOD-1)*.2f,(float)(i%PERIOD)/PERIOD,i/PERIOD==1?1:0)).toList();
    DragonbirdRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=.31f; }
    @Override public ResourceLocation getTextureLocation(Dragonbird mob){return SKIN;}
    @Override public void render(Dragonbird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        int stretch=Math.round(mob.spread(partial)*5);
        int row=stretch>0?stretch+1:mob.getDeltaMovement().horizontalDistanceSqr()>.0009?1:0;
        int phase=Math.floorMod((int)((mob.tickCount+partial)*(row==0?.19f:row==1?2.1f:2.7f))+mob.getId(),PERIOD);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,0,-.085f);
        pose.scale(SCALE,SCALE,SCALE);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        for(var f:FRAMES.get(row*PERIOD+phase)){
            float u=(f.tile()%8)*16+.5f,v=(f.tile()/8)*16+.5f;
            vert(pose.last(),out,f.a(),f.normal(),u,v+15,light,overlay);
            vert(pose.last(),out,f.b(),f.normal(),u+15,v+15,light,overlay);
            vert(pose.last(),out,f.c(),f.normal(),u+15,v,light,overlay);
            vert(pose.last(),out,f.d(),f.normal(),u,v,light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
    private static void vert(PoseStack.Pose p,VertexConsumer o,V a,V n,float u,float v,int l,int overlay){
        o.addVertex(p,(float)a.x(),(float)a.y(),(float)a.z()).setColor(-1).setUv(u/ATLAS,v/ATLAS)
                .setOverlay(overlay).setLight(l).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
