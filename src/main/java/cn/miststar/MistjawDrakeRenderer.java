package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import cn.miststar.MistjawDrakeGeometry.Pass;

final class MistjawDrakeRenderer extends EntityRenderer<MistjawDrake> {
    private static final ResourceLocation HIDE=ResourceLocation.parse("miststar:textures/entity/mistjaw_drake.png");
    private static final ResourceLocation GLASS=ResourceLocation.parse("miststar:textures/entity/mistjaw_drake_glass.png");
    private final ModelPart hide=MistjawDrakeParts.bake(Pass.BODY),glass=MistjawDrakeParts.bake(Pass.GLASS);
    MistjawDrakeRenderer(EntityRendererProvider.Context context) { super(context);shadowRadius=.55f; }
    @Override public ResourceLocation getTextureLocation(MistjawDrake mob) { return HIDE; }
    @Override public void render(MistjawDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float body=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        float gape=mob.gape(partial);
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*2,0,1):.77f*(1-gape);
        float age=(mob.tickCount+partial)*3.9f;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-body));
        pose.scale(1,-1,1);
        MistjawDrakeParts.animate(hide,Pass.BODY,age,walk,gape);
        MistjawDrakeParts.animate(glass,Pass.GLASS,age,walk,gape);
        hide.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(HIDE)),light,overlay);
        glass.render(pose,buffers.getBuffer(RenderType.entityTranslucent(GLASS)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
