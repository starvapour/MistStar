package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SandSpongeRenderer extends EntityRenderer<SandSponge> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/sand_sponge.png");
    private final ModelPart root=SandSpongeParts.bake();
    SandSpongeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.25f;
    }
    @Override public ResourceLocation getTextureLocation(SandSponge mob) { return SKIN; }
    @Override public void render(SandSponge mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*18,0,1):.8f;
        float rise=mob.arch>0?Mth.sin((mob.arch-partial)*Mth.PI/18):0;
        SandSpongeParts.animate(root,age,walk);
        pose.scale(16*(1-.23f*rise),16*(1+1.45f*rise),16*(1-.17f*rise));
        pose.scale(1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
