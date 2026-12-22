package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GoldscaleButterflyRenderer extends EntityRenderer<GoldscaleButterfly> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/goldscale_butterfly.png");
    private final ModelPart root=GoldscaleButterflyParts.bake();
    GoldscaleButterflyRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.21f;}
    @Override public ResourceLocation getTextureLocation(GoldscaleButterfly mob){return SKIN;}
    @Override public void render(GoldscaleButterfly mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial+mob.getId()%66;
        GoldscaleButterflyParts.applyVisualPose(root,mob.folded()?16:age);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,GoldscaleButterfly.LIFT,0);
        pose.scale(-1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
