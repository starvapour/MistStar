package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class BoneAntRenderer extends EntityRenderer<BoneAnt> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/bone_ant.png");
    private final ModelPart root=BoneAntParts.bake();
    BoneAntRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.1f;
    }
    @Override public ResourceLocation getTextureLocation(BoneAnt mob) { return SKIN; }
    @Override public void render(BoneAnt mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*3,0,1):.6f;
        BoneAntParts.animate(root,age,walk,mob.loaded() || !mob.isAddedToLevel());
        pose.scale(.62f,-.62f,.62f);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
