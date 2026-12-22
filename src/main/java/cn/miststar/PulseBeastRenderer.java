package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class PulseBeastRenderer extends EntityRenderer<PulseBeast> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/pulse_beast.png");
    private final PulseBeastParts parts=new PulseBeastParts();
    PulseBeastRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.34f;}
    @Override public ResourceLocation getTextureLocation(PulseBeast mob){return SKIN;}
    @Override public void render(PulseBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;
        float step=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*2,0,1):.44f;
        ModelPart root=parts.pose(age,step,mob.raised(partial),mob.down(partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
