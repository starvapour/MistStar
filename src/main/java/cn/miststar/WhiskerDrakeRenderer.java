package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class WhiskerDrakeRenderer extends EntityRenderer<WhiskerDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/"+WhiskerDrake.ID+".png");
    private static final ResourceLocation SHUT=ResourceLocation.parse("miststar:textures/entity/"+WhiskerDrake.ID+"_sleep.png");
    private static final ResourceLocation POINTS=ResourceLocation.parse("miststar:"+StarlitWhiskerDrakeGeometry.POINT_MASK);
    private final StarlitWhiskerDrakeParts rig=StarlitWhiskerDrakeParts.bake();
    WhiskerDrakeRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=1.07f;}
    @Override public ResourceLocation getTextureLocation(WhiskerDrake mob){return SKIN;}
    @Override public void render(WhiskerDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float angle=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        boolean preview=!mob.isAddedToLevel();
        float rest=mob.rest(partial),effort=mob.effort(partial),k=mob.getScale();
        float stride=preview?(mob.mode()==WhiskerDrake.WALK?1:0):Mth.clamp(mob.walkAnimation.speed(partial)*2.7f,0,1);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float age=(mob.tickCount+partial)*2f;
        rig.apply(age,preview?age:mob.walkAnimation.position(partial)*18.5f/k,stride,rest,effort);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-angle));
        pose.scale(-k,-k,k);
        rig.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(rest>.74f?SHUT:SKIN)),light,overlay);
        if(preview?mob.mode()==WhiskerDrake.REST:mob.level().isNight()){
            // Only the 27 small shaft patches are visible in this mask. Its alpha already encodes the falloff.
            rig.root.render(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(POINTS,false)),LightTexture.FULL_BRIGHT,overlay);
        }
        if (preview ? mob.mode()==WhiskerDrake.STRAIN : mob.bound()) {
            pose.scale(-1,-1,1);
            SilkCurtain.draw(pose,buffers,light,age,effort);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
