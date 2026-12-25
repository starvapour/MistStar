package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SiltMimicRenderer extends EntityRenderer<SiltMimic> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/silt_mimic.png");
    private final ModelPart model=SiltMimicModel.bake();
    SiltMimicRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(SiltMimic mob) { return SKIN; }
    @Override public void render(SiltMimic mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float time=(mob.tickCount+partial)*.14f;
        boolean rest=mob.mode()==SiltMimic.WALL;
        float spread=mob.mode()==SiltMimic.OPEN?1:rest?0:!mob.isAddedToLevel()?.5f-.5f*(float)Math.cos(time*.35f):.25f+.18f*(float)Math.sin(time);
        if (mob.stunned()) spread=0;
        SiltMimicModel.pose(model,spread,time);
        int half=mob.half();
        for (int i=0;i<6;i++) model.getChild("a"+i).visible=half==0 || (i<3)==(half==1);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(rest?-90*Math.round(mob.getYRot()/90f):-yaw));
        float scale=mob.getScale();
        if (rest && scale<=1) pose.translate(0,0,-.5+.138*scale);
        pose.scale(half==0?scale:scale*.64f,-scale,scale);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0),-1);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
