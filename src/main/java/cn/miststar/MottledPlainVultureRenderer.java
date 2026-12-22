package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class MottledPlainVultureRenderer extends EntityRenderer<MottledPlainVulture> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/mottled_plain_vulture.png");
    private final MottledPlainVultureGeometry rig=new MottledPlainVultureGeometry();
    private final RaptorModel model=new RaptorModel(rig);

    MottledPlainVultureRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.31f;
    }

    @Override public ResourceLocation getTextureLocation(MottledPlainVulture mob) { return SKIN; }

    @Override public void render(MottledPlainVulture mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float fold=mob.folded(partial);
        float age=mob.tickCount+partial+mob.getId()%17;
        float bank=Mth.clamp(Mth.wrapDegrees(mob.getYRot()-mob.yRotO)*.12f,-.46f,.46f);
        float stroke=mob.getDeltaMovement().y>.12?1f:(float)(.55+.42*Math.sin(age*.07));
        rig.animate(age,bank,stroke,fold);
        draw(mob,yaw,fold,pose,buffers,light);
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    void renderFlight(MottledPlainVulture mob,float age,PoseStack pose,MultiBufferSource buffers,int light) {
        rig.animate(age,0,1,0);
        draw(mob,0,0,pose,buffers,light);
    }

    private void draw(MottledPlainVulture mob,float yaw,float fold,PoseStack pose,MultiBufferSource buffers,int light) {
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,.318-.06*fold,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
    }
}
