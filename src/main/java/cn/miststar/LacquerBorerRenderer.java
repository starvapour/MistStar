package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class LacquerBorerRenderer extends EntityRenderer<LacquerBorer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/lacquer_borer.png");
    LacquerBorerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.05f;
    }
    @Override public ResourceLocation getTextureLocation(LacquerBorer mob) { return SKIN; }
    @Override public void render(LacquerBorer mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var face=mob.face();
        boolean preview=!mob.isAddedToLevel();
        boolean far=!preview && entityRenderDispatcher.distanceToSqr(mob)>100;
        float age=mob.tickCount+partial+(preview?0:mob.getId()%17);
        float lift=preview?.5f+.5f*(float)Math.cos(age*2*Math.PI/LacquerBorerGeometry.CYCLE):mob.lip(partial);
        pose.pushPose();
        if (face!=null) {
            pose.translate(0,LacquerBorer.HEIGHT*.5,0);
            pose.mulPose(Axis.YP.rotationDegrees(180-face.toYRot()));
            pose.translate(0,0,LacquerBorer.WIDTH*.5-.011*lift);
            pose.mulPose(Axis.XP.rotationDegrees(90-lift*5));
        } else {
            pose.translate(0,.001+.025*lift,0);
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(lift*11));
            pose.scale(-1,-1,1);
        }
        LacquerBorerParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),
                age,lift,light,LivingEntityRenderer.getOverlayCoords(mob,0),far);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
