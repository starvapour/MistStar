package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class JointclawMonkeyRenderer extends EntityRenderer<JointclawMonkey> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/jointclaw_monkey.png");
    private final ModelPart model=JointclawMonkeyParts.bake();
    JointclawMonkeyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.27f;
    }
    @Override public ResourceLocation getTextureLocation(JointclawMonkey mob) { return SKIN; }
    @Override public void render(JointclawMonkey mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean preview=!mob.isAddedToLevel();
        int claws=preview?2:mob.claws();
        float climb=mob.onClimbable()?1:0;
        float strike=climb>0?0:switch(claws) { case 1->.58f; case 2->.83f; case 3->1f; default->0; };
        float grip=climb>0?.86f:claws==3?.3f:0;
        float swing=climb>0?Mth.sin((mob.tickCount+partial)*.55f)*.67f
                :claws>0?0:Mth.sin(mob.walkAnimation.position(partial)*.98f)*Math.min(1,mob.walkAnimation.speed(partial)*2);
        JointclawMonkeyParts.animate(model,climb,grip,swing,strike,claws);
        if (!preview) {
            var head=model.getChild("body").getChild("head");
            head.yRot+=Mth.clamp(Mth.wrapDegrees(mob.getYHeadRot()-yaw),-36f,36f)*Mth.DEG_TO_RAD;
            head.xRot+=Mth.clamp(mob.getViewXRot(partial),-22f,22f)*Mth.DEG_TO_RAD;
        }
        pose.pushPose();
        pose.translate(0,.01,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        // 模型的 .028 已经是每个单位对应的格数
        pose.scale(-16,-16,16);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
