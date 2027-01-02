package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class PolarGullRenderer extends EntityRenderer<PolarGull> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/polar_gull.png");
    private final PolarGullParts model=new PolarGullParts();
    PolarGullRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.15f;
    }
    @Override public ResourceLocation getTextureLocation(PolarGull mob) { return SKIN; }
    @Override protected float getShadowRadius(PolarGull mob) { return shadowRadius*mob.getScale(); }
    @Override public void render(PolarGull mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float spread=mob.isAddedToLevel()?mob.spread(partial):.5f-.5f*Mth.cos(age*.09f);
        float bank=mob.isAddedToLevel()?mob.bank(partial):.25f*Mth.sin(age*.12f);
        model.animate(age,spread,bank);
        float scale=16*PolarGullGeometry.SCALE*mob.getScale();
        pose.mulPose(Axis.XP.rotationDegrees(-mob.getViewXRot(partial)*spread));
        pose.scale(-scale,-scale,scale);
        model.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        if (FishSnatch.small(mob.getMainHandItem())) {
            var body=model.root.getChild("body");
            body.translateAndRotate(pose);
            body.getChild("head").translateAndRotate(pose);
            pose.translate(0,1.64/16,-7.45/16);
            pose.scale(-1,-1,1);
            FishInBeak.draw(mob,pose,buffers,light,1.13F);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
