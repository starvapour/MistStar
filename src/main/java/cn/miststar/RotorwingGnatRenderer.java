package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class RotorwingGnatRenderer extends EntityRenderer<RotorwingGnat> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/rotorwing_gnat.png");
    RotorwingGnatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.035f;
    }
    @Override public ResourceLocation getTextureLocation(RotorwingGnat mob) { return SKIN; }
    @Override public void render(RotorwingGnat mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.translate(0,RotorwingGnat.LIFT,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        RotorwingGnatParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),age*5+mob.getId()%48,light,LivingEntityRenderer.getOverlayCoords(mob,0),false);
        RotorwingGnatParts.draw(pose,buffers.getBuffer(RenderType.entityTranslucent(SKIN)),age*5+mob.getId()%48,light,LivingEntityRenderer.getOverlayCoords(mob,0),true);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
