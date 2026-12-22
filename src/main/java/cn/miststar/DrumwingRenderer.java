package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class DrumwingRenderer extends EntityRenderer<Drumwing> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/drumwing_butterfly.png");
    private final ModelPart model=DrumwingParts.bake();
    DrumwingRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.09f;
    }
    @Override public ResourceLocation getTextureLocation(Drumwing mob) { return SKIN; }
    @Override public void render(Drumwing mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        DrumwingParts.animate(model,age+mob.getId()%17);
        pose.pushPose();
        pose.translate(0,Drumwing.LIFT,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
