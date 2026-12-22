package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CaveBeetleRenderer extends EntityRenderer<CaveBeetle> {
    static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/cave_scavenger_beetle.png");
    private final ModelPart root=CaveScavengerBeetleParts.bake();
    CaveBeetleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.1f;
    }
    @Override public ResourceLocation getTextureLocation(CaveBeetle mob) { return SKIN; }
    @Override public void render(CaveBeetle mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(.45f,-.45f,.45f);
        float swim=mob.onGround()?0:1;
        CaveScavengerBeetleParts.animate(root,age,1-swim,swim);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
