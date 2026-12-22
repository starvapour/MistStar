package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class RockplateGiantDrakeRenderer extends EntityRenderer<RockplateGiantDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(RockplateGiantDrakeGeometry.TEXTURE);
    RockplateGiantDrakeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=1.56f;
    }
    @Override public ResourceLocation getTextureLocation(RockplateGiantDrake mob) { return SKIN; }
    @Override public void render(RockplateGiantDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-RockplateGiantDrakeGeometry.SX,-RockplateGiantDrakeGeometry.SY,RockplateGiantDrakeGeometry.SZ);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        boolean walk=mob.isAddedToLevel() && mob.walkAnimation.speed(partial)>.025f;
        RockplateGiantDrakeParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),
                mob.walkAnimation.position(partial)*8,mob.rise(partial),mob.sip(partial),walk,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
