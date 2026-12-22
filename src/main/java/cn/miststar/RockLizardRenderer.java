package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class RockLizardRenderer extends EntityRenderer<RockLizard> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/rock_lizard.png");
    private final ModelPart root=RockLizardParts.bake();

    RockLizardRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.07f;
    }
    @Override public ResourceLocation getTextureLocation(RockLizard mob) { return SKIN; }
    @Override public void render(RockLizard mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean wall=mob.onClimbable();
        pose.pushPose();
        if (wall) {
            var face=mob.wall();
            pose.translate(face.getStepX()*.085,.04,face.getStepZ()*.085);
            pose.mulPose(Axis.YP.rotationDegrees(180-face.toYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(90));
        } else pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        float cycle=mob.isAddedToLevel() && !wall?mob.walkAnimation.position(partial)*.5f:(mob.tickCount+partial)/12;
        RockLizardParts.animate(root,cycle-(float)Math.floor(cycle));
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
