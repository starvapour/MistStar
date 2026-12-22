package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class EmberMouseRenderer extends EntityRenderer<EmberMouse> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse(EmberMouseGeometry.TEXTURE);
    private final EmberMouseParts model=new EmberMouseParts();
    EmberMouseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.09f;
    }
    @Override public ResourceLocation getTextureLocation(EmberMouse mob) { return TEXTURE; }
    @Override protected float getShadowRadius(EmberMouse mob) { return shadowRadius*mob.getScale(); }
    @Override public void render(EmberMouse mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(scale,-scale,scale);
        boolean preview=!mob.isAddedToLevel();
        float speed=preview?.52f:Math.clamp(mob.walkAnimation.speed(partial)*2,0,1);
        model.animate(preview?mob.tickCount+partial:mob.walkAnimation.position(partial)*3,
                !preview && mob.sheltered()?1:0,speed);
        model.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),light,
                LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
