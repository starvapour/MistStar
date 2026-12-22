package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SnowRabbitRenderer extends EntityRenderer<SnowRabbit> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/snow_crystal_rabbit.png");
    private final ModelPart root=SnowCrystalRabbitParts.bake();
    SnowRabbitRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.16f;
    }
    @Override public ResourceLocation getTextureLocation(SnowRabbit mob) { return SKIN; }
    @Override public void render(SnowRabbit mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.curled()) pose.translate(.012*Mth.sin(age*2.3f),0,0);
        // 交付缩尺以单个像素为单位，抵消 ModelPart 内置的十六分之一换算
        float unit=16*mob.getAgeScale()*mob.getScale();
        pose.scale(unit,-unit,unit);
        SnowCrystalRabbitParts.animate(root,age,mob.isAddedToLevel() && !mob.onGround() && !mob.curled()?1:0,mob.curled()?1:0);
        var head=root.getChild("torso").getChild("head");
        head.xScale=head.yScale=head.zScale=mob.isBaby()?1.16f:1;
        head.getChild("ear_n").yScale=head.getChild("ear_p").yScale=mob.isBaby()?.7f:1;
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
