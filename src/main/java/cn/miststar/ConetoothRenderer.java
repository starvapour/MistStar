package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class ConetoothRenderer extends EntityRenderer<Conetooth> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/conetooth_cave_fish.png");
    private final ModelPart model=ConetoothCaveFishGeometry.bake();

    ConetoothRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Conetooth fish) { return SKIN; }
    @Override public void render(Conetooth fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        float phase=((fish.tickCount+(fish.isAddedToLevel()?fish.getId():0))%32+partial)*(Mth.TWO_PI/32);
        float speed=Mth.clamp((float)fish.getDeltaMovement().length()*4,0,1);
        ConetoothCaveFishParts.animate(model,phase,speed);
        float scale=fish.getScale();
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-scale,-scale,scale);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fish))),light,
                LivingEntityRenderer.getOverlayCoords(fish,0));
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
