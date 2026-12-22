package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class IrrigatorDrakeRenderer extends EntityRenderer<IrrigatorDrake> {
    private static final ResourceLocation ADULT=ResourceLocation.parse("miststar:textures/entity/irrigator_drake.png");
    private static final ResourceLocation YOUNG=ResourceLocation.parse("miststar:textures/entity/irrigator_drake_cave_juvenile.png");
    private final ModelPart body=IrrigatorDrakeParts.bakeBody(),wings=IrrigatorDrakeParts.bakeWings();
    IrrigatorDrakeRenderer(EntityRendererProvider.Context ctx){ super(ctx);shadowRadius=.13f; }
    @Override public ResourceLocation getTextureLocation(IrrigatorDrake d){return d.young()?YOUNG:ADULT;}
    @Override public void render(IrrigatorDrake d,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (d.isInvisible()) return;
        float bodyYaw=Mth.rotLerp(partial,d.yBodyRotO,d.yBodyRot);
        float t=d.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(d,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-bodyYaw));
        if (d.young()) {
            int frame=switch (d.mode()) {
                case IrrigatorDrake.RUN -> (int)(t/4)%2+1;
                case IrrigatorDrake.COVER -> 3;
                default -> 0;
            };
            IrrigatorChick.draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(YOUNG)),frame,light,overlay);
        } else {
            float flight=d.onGround() && d.mode()==IrrigatorDrake.FLY?0:1;
            float water=!d.isAddedToLevel() && d.mode()==IrrigatorDrake.POUR?1-(t%22)/22:d.fullness(partial);
            pose.scale(1,-1,1);
            IrrigatorDrakeParts.animate(body,t,flight,water);
            IrrigatorDrakeParts.animate(wings,t,flight,water);
            body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(ADULT)),light,overlay);
            wings.render(pose,buffers.getBuffer(RenderType.entityTranslucent(ADULT)),light,overlay);
        }
        pose.popPose();
        super.render(d,yaw,partial,pose,buffers,light);
    }
}
