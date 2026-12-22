package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class RockplateGiantDrakeRenderer extends EntityRenderer<RockplateGiantDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/rockplate_giant_drake.png");
    private final RockplateGiantDrakeParts model=new RockplateGiantDrakeParts();
    RockplateGiantDrakeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=1.56f;
    }
    @Override public ResourceLocation getTextureLocation(RockplateGiantDrake mob) { return SKIN; }
    @Override public void render(RockplateGiantDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float size=mob.getScale();
        pose.scale(-size,-size,size);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        model.animate(mob,partial);
        model.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
