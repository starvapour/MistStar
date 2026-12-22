package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class PelagicWindDancerRenderer extends EntityRenderer<PelagicWindDancer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(PelagicWindDancerMesh.COLOR);
    private static final ResourceLocation GLAND=ResourceLocation.parse(PelagicWindDancerMesh.WEAK_MASK);
    PelagicWindDancerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.31f;
    }
    @Override public ResourceLocation getTextureLocation(PelagicWindDancer mob) { return SKIN; }
    @Override public void render(PelagicWindDancer mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var frame=PelagicWindDancerGeometry.frame(mob.tickCount+partial,mob.isAddedToLevel()?mob.spread(partial):.9f);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-mob.getViewXRot(partial)));
        pose.mulPose(Axis.ZP.rotationDegrees(-mob.bank(partial)*29));
        PelagicWindDancerMesh.draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay,frame,false);
        PelagicWindDancerMesh.draw(pose.last(),buffers.getBuffer(PelagicWindDancerMesh.weakType(GLAND)),light,overlay,frame,true);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
