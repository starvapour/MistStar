package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class FishingBeastRenderer extends EntityRenderer<FishingBeast> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/fishing_beast.png");
    private final ModelPart model=FishingBeastParts.bake();
    FishingBeastRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.66f;
    }
    @Override public ResourceLocation getTextureLocation(FishingBeast mob) { return SKIN; }
    @Override public void render(FishingBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float cast=mob.isAddedToLevel()?mob.cast(partial):1f;
        float snap=mob.snap(partial);
        FishingBeastParts.animate(model,age,0);
        var body=model.getChild("body");
        float step=Mth.sin(mob.walkAnimation.position(partial)*.72f)*mob.walkAnimation.speed(partial)*.49f*(1-cast);
        body.getChild("front_upper_l").xRot+=step;
        body.getChild("front_upper_r").xRot-=step;
        body.getChild("hind_upper_l").xRot-=step;
        body.getChild("hind_upper_r").xRot+=step;
        var head=body.getChild("head");
        head.xRot+=.026f*Mth.sin(age*.1f)-.14f*snap;
        head.yRot+=Mth.clamp(Mth.wrapDegrees(mob.getYHeadRot()-yaw),-32f,32f)*Mth.DEG_TO_RAD;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        FishingBeastParts.renderTail(pose,out,light,overlay,age,0,.38f+.58f*cast,cast,snap);
        model.render(pose,out,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
