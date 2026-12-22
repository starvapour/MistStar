package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class TaijiBirdRenderer extends EntityRenderer<TaijiBird> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/taiji_bird.png");
    private final ModelPart root=TaijiBirdParts.bake();
    TaijiBirdRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.25f;
    }
    @Override public ResourceLocation getTextureLocation(TaijiBird mob) { return SKIN; }
    @Override public void render(TaijiBird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float spread=!mob.isAddedToLevel() || mob.posture()!=0?1:0;
        float turn=mob.posture()==3?age%12/12:0;
        TaijiBirdParts.animate(root,age,spread,turn);
        pose.scale(-1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
