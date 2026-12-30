package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.DragonbirdGeometry.*;

final class DragonbirdRenderer extends EntityRenderer<Dragonbird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/crimson_ring_dragonbird.png");
    private static final int PERIOD=16;
    private static final BoxFrames FRAMES=bake();

    private static BoxFrames bake() {
        var out=new BoxFrames.Baker(PERIOD*7);
        for (int i=0;i<PERIOD*7;i++) {
            var faces=frame(Math.max(0,i/PERIOD-1)*.2f,(float)(i%PERIOD)/PERIOD,i/PERIOD==1?1:0);
            out.begin(faces.size());
            for (var f:faces) {
                float u=(f.tile()%8)*16+.5f,v=(f.tile()/8)*16+.5f;
                var n=f.normal();
                out.normal(n.x(),n.y(),n.z());
                vert(out,f.a(),u,v+15);
                vert(out,f.b(),u+15,v+15);
                vert(out,f.c(),u+15,v);
                vert(out,f.d(),u,v);
            }
        }
        return out.finish();
    }

    private static void vert(BoxFrames.Baker out,V a,float u,float v) {
        out.vertex(a.x(),a.y(),a.z(),u/ATLAS,v/ATLAS);
    }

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
        var batch=new EntityFaces(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay,-1);
        FRAMES.draw(row*PERIOD+phase,batch);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
