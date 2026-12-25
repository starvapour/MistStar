package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class FootmawDrakeRenderer extends EntityRenderer<FootmawDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/footmaw_drake.png");
    private final FootmawDrakeParts parts=new FootmawDrakeParts();
    FootmawDrakeRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.84f;}
    @Override public ResourceLocation getTextureLocation(FootmawDrake mob){return SKIN;}
    @Override public void render(FootmawDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;
        float step=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*3,0,1):.65f*mob.blend(FootmawDrake.WALK,partial);
        var root=parts.pose(age,step,mob.blend(FootmawDrake.DRINK,partial),mob.blend(FootmawDrake.KICK,partial),
                mob.blend(FootmawDrake.ROLL,partial),mob.blend(FootmawDrake.FEAR,partial),mob.blend(FootmawDrake.FEED,partial),mob.blend(FootmawDrake.LOOK,partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
