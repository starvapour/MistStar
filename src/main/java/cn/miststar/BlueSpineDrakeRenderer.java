package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class BlueSpineDrakeRenderer extends EntityRenderer<BlueSpineDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/blue_spine_drake.png");
    private final ModelPart root=BlueSpineDrakeParts.bake();

    BlueSpineDrakeRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(BlueSpineDrake mob) {
        return mob.late()?BlueSpineDrakeLateShortspurDisplay.TEX:SKIN;
    }
    @Override public void render(BlueSpineDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.55,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-mob.getViewXRot(partial)));
        if (mob.late()) {
            pose.translate(0,-.34,0);
            BlueSpineDrakeLateShortspurDisplay.draw(pose,buffers,light,mob.diving()?-.48f:.32f*Mth.sin(age*.37f));
        } else {
            pose.translate(0,-.64,0);
            pose.scale(-1,-1,1);
            BlueSpineDrakeParts.animate(root,mob.wings.render(mob,partial),mob.diving()?.45f:1,mob.diving()?0:.8f,mob.diving()?1:0,0);
            root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
