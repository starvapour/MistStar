package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class MottledPlainVultureRenderer extends EntityRenderer<MottledPlainVulture> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(MottledPlainVultureMesh.TEXTURE);
    MottledPlainVultureRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.31f;
    }
    @Override public ResourceLocation getTextureLocation(MottledPlainVulture mob) { return SKIN; }
    @Override public void render(MottledPlainVulture mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float fold=mob.folded(partial);
        float age=mob.tickCount+partial+mob.getId()%17;
        float bank=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(mob.getYRot()-mob.yRotO)*.12f,-.46f,.46f);
        float stroke=mob.getDeltaMovement().y>.12?1f:(float)(.55+.42*Math.sin(age*.07));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,.318-.06*fold,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        MottledPlainVultureMesh.render(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                overlay,age*2.7f,bank,stroke,fold);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
