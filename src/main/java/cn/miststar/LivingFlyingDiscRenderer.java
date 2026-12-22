package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class LivingFlyingDiscRenderer extends EntityRenderer<LivingFlyingDisc> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/living_flying_disc.png");
    private final ModelPart root=LivingFlyingDiscParts.bake();
    LivingFlyingDiscRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.24f;}
    @Override public ResourceLocation getTextureLocation(LivingFlyingDisc mob){return SKIN;}
    @Override public void render(LivingFlyingDisc mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial+mob.getId()%8;
        LivingFlyingDiscParts.animate(root,age,Mth.clamp(mob.getViewXRot(partial)*Mth.DEG_TO_RAD,-.16f,.16f));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,LivingFlyingDisc.LIFT,0);
        pose.scale(-1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
