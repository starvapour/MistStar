package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class GhostfireAntRenderer extends EntityRenderer<GhostfireAnt> {
    GhostfireAntRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.04f;
    }
    @Override public ResourceLocation getTextureLocation(GhostfireAnt mob) { return EmeraldGlintAntMesh.COLOR; }
    @Override public void render(GhostfireAnt mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float fuse=mob.fuse()==0?0:mob.fuse()+partial;
        float curl=Mth.clamp((fuse-2)/6,0,1);
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*4,0,1):.82f;
        var frame=EmeraldGlintAntGeometry.frame(age*3.8f,walk*(1-curl));
        float angle=Math.max(0,fuse-8)*.74f;
        var scene=EmeraldGlintAntGeometry.pose(frame,curl,angle);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        EmeraldGlintAntMesh.draw(pose.last(),buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(mob))),
                light,overlay,scene,-1);
        if (!mob.maskOff) {
            int alpha=mob.fuse()>0?255:(int)(190+60*Mth.sin(age*.41f+mob.getId()));
            EmeraldGlintAntMesh.draw(pose.last(),buffers.getBuffer(RenderType.entityTranslucent(EmeraldGlintAntMesh.TAIL)),
                    light,overlay,scene,alpha);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
