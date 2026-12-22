package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SpringDrakeRenderer extends EntityRenderer<SpringDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/spring_drake.png");
    private final ModelPart root=SpringDrakeParts.bake();
    SpringDrakeRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(SpringDrake drake) { return SKIN; }
    @Override public void render(SpringDrake drake,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (drake.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,drake.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-drake.getViewXRot(partial)));
        float unit=16*drake.getScale();
        pose.scale(-unit,-unit,unit);
        pose.translate(0,0,-6.15f*SpringDrakeGeometry.SCALE/16);
        SpringDrakeParts.animate(root,drake.tickCount+partial,.88f);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(drake,0));
        pose.popPose();
        super.render(drake,yaw,partial,pose,buffers,light);
    }
}
