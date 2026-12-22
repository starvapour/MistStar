package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class TridentCrabRenderer extends EntityRenderer<TridentCrab> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/trident_crab.png");
    // 各剖面的深坑不在正中，双坑以较深的一侧对准蟹身
    private static final float[] PIT_X={9,7.5f,8.5f,5},PIT_Z={9,8,6.5f,5.5f};
    private final ModelPart root=TridentCrabParts.bake();
    TridentCrabRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.15f;
    }
    @Override public ResourceLocation getTextureLocation(TridentCrab mob) { return SKIN; }
    @Override public void render(TridentCrab mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        if (mob.molting() && mob.isAlive() && mob.onGround() && !mob.isInWater()) {
            float width=.32f+.08f*mob.pitStage();
            pose.pushPose();
            pose.scale(width,.32f,width);
            int style=mob.pitStyle();
            pose.translate(-PIT_X[style]/16,.004,-PIT_Z[style]/16);
            SpecimenModels.render(pose,buffers,SpecimenModels.RIMS[style],light);
            pose.popPose();
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*18,0,1):.8f;
        TridentCrabParts.animate(root,age,walk,mob.molting()?1:0);
        pose.scale(1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
