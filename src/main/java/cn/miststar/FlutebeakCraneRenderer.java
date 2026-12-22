package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class FlutebeakCraneRenderer extends EntityRenderer<FlutebeakCrane> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/flutebeak_crane.png");
    private final FlutebeakCraneParts parts=new FlutebeakCraneParts();
    FlutebeakCraneRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.21f;}
    @Override public ResourceLocation getTextureLocation(FlutebeakCrane mob){return SKIN;}
    @Override public void render(FlutebeakCrane mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;

        ModelPart root=parts.pose(age,mob.flight(partial),mob.song(partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
