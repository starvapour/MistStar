package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class HongTurtleRenderer extends EntityRenderer<HongTurtle> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/hong_turtle.png");
    private final ModelPart model=HongTurtleParts.bake();
    HongTurtleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.62f;
    }
    @Override public ResourceLocation getTextureLocation(HongTurtle mob) { return SKIN; }
    @Override protected float getShadowRadius(HongTurtle mob) { return shadowRadius*mob.getScale(); }
    @Override public void render(HongTurtle mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        HongTurtleParts.animate(model,age,mob.isAddedToLevel()?mob.swim(partial):.8f,
                mob.walkAnimation.position(partial)*.91f,mob.walkAnimation.speed(partial)*2);
        pose.pushPose();
        float scale=mob.getScale();
        pose.translate(0,1.5*scale,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-scale,-scale,scale);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
