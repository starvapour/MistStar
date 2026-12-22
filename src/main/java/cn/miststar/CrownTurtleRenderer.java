package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CrownTurtleRenderer extends EntityRenderer<CrownTurtle> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/gilded_crown_turtle.png");
    private final ModelPart root=GildedCrownTurtleParts.bake();
    CrownTurtleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.48f;
    }
    @Override public ResourceLocation getTextureLocation(CrownTurtle mob) { return SKIN; }
    @Override public void render(CrownTurtle mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale()*(mob.isBaby()?.5f:1);
        pose.scale(scale,scale,scale);
        pose.translate(0,.21,0);
        pose.scale(1,-1,1);
        GildedCrownTurtleParts.animate(root,age,mob.isInWater() || !mob.isAddedToLevel()?1:0,mob.tuck(partial));
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
