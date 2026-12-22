package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SpiralHornDrakeRenderer extends EntityRenderer<SpiralHornDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/spiral_horn_drake.png");
    private final ModelPart model=SpiralHornDrakeParts.bake();

    SpiralHornDrakeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.92f;
    }
    @Override public ResourceLocation getTextureLocation(SpiralHornDrake mob) { return SKIN; }
    @Override public void render(SpiralHornDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float walk=mob.isAddedToLevel()?Math.min(1,mob.walkAnimation.speed(partial)*3):.4f;
        float look=mob.stance()==SpiralHornDrake.REST?Mth.wrapDegrees(mob.getYHeadRot()-yaw)*Mth.DEG_TO_RAD:0;
        float phase=(age+Math.floorMod(mob.getId(),160))%160;
        float toss=mob.stance()==SpiralHornDrake.BRAKE?.65f:phase<19?Mth.sin(phase*Mth.PI/19):0;
        float stride=mob.isAddedToLevel()?mob.walkAnimation.position(partial)*5.5f:age;
        SpiralHornDrakeParts.animate(model,age,walk,look,toss,mob.brace(partial),3);
        // 四足按实际位移交替迈步，头尾呼吸仍按时间推进
        for (var s:SpiralHornDrakeGeometry.SECTIONS) {
            if (s.side()==0 || !s.parent().isEmpty()) continue;
            var leg=SpiralHornDrakeGeometry.pose(s,stride,walk,0,0,mob.brace(partial),3);
            model.getChild(s.id()).setPos(leg.x(),leg.y(),leg.z());
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
