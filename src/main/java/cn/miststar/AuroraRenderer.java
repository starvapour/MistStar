package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.AuroraFishGeometry.*;

final class AuroraRenderer extends EntityRenderer<AuroraFish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/aurora_fish.png");
    private static final ResourceLocation LIGHT=ResourceLocation.parse("miststar:textures/entity/aurora_fish_internal_pulse.png");
    private final AuroraFishParts model=new AuroraFishParts();

    AuroraRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(AuroraFish mob) { return SKIN; }

    @Override public void render(AuroraFish mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial+Math.floorMod(mob.getId(),CYCLE);
        float speed=Mth.clamp((float)mob.getDeltaMovement().length()*4,0,1);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.mulPose(Axis.YP.rotation(.09f*Mth.sin(age*.54f)));
        if (mob.onGround() && !mob.isInWater()) pose.mulPose(Axis.ZP.rotationDegrees(90));
        pose.scale(-SCALE,-SCALE,SCALE);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        model.animate(age,speed);
        float phase=mob.pulsePhase()+partial;
        if (phase>=14 && phase<41)
            model.glow(pose,buffers.getBuffer(RenderType.entityTranslucent(LIGHT)),overlay,phase);
        model.glass(pose,buffers.getBuffer(RenderType.entityTranslucent(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
