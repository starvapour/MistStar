package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class RidgebackRenderer extends EntityRenderer<Ridgeback> {
    private final ModelPart root=RidgebackFishParts.bake();
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/ridgeback_fish.png");
    RidgebackRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.28f; }
    @Override public ResourceLocation getTextureLocation(Ridgeback e) { return SKIN; }
    @Override public void render(Ridgeback mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        float age=mob.tickCount+partial;
        if (mob.fry()) {
            if (mob.isAddedToLevel()) {
                pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
                if (!mob.isInWater() && mob.onGround()) {
                    pose.translate(0,.19*mob.getScale(),0);
                    pose.mulPose(Axis.ZP.rotationDegrees(90));
                }
            }
            pose.translate(0,.09*mob.getScale(),0);
            AlgaRaftRenderer.fry(mob,age,pose,draw,light);
            pose.popPose();
            super.render(mob,yaw,partial,pose,draw,light);
            return;
        }
        float elapsed=mob.elapsed()+partial;
        boolean air=mob.stage()==Ridgeback.AIR;
        if (mob.isAddedToLevel()) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.translate(0,.15,0);
            if (air) pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial,mob.xRotO,mob.getXRot())));
            if (mob.stage()==Ridgeback.FEAST) pose.mulPose(Axis.ZP.rotationDegrees(360*Math.min(elapsed/14,1)));
            if (!mob.isInWater() && !air && mob.onGround()) pose.mulPose(Axis.ZP.rotationDegrees(90));
        }
        float scale=16*mob.getScale();
        pose.scale(scale,-scale,scale);
        RidgebackFishParts.animate(root,air?elapsed*.65f:age,.84f,air?1:0);
        root.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
