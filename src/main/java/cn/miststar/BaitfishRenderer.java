package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class BaitfishRenderer extends EntityRenderer<Baitfish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/baitfish.png");
    private final net.minecraft.client.model.geom.ModelPart root=BaitfishParts.bake();
    BaitfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Baitfish fish) { return SKIN; }
    @Override public void render(Baitfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (fish.isAddedToLevel() && !fish.isInWater()) pose.mulPose(Axis.ZP.rotationDegrees(90));
        float k=fish.getScale();
        pose.scale(-k,-k,k);
        float unit=BaitfishGeometry.SCALE/16;
        pose.translate(0,.66f*unit,-3.605f*unit);
        BaitfishParts.animate(root,((fish.tickCount+partial+fish.getId())/BaitfishGeometry.CYCLE)%1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(fish,0),-1);
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
