package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class LacquerBorerRenderer extends EntityRenderer<LacquerBorer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(LacquerBorerGeometry.TEXTURE);
    LacquerBorerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.05f;
    }
    @Override public ResourceLocation getTextureLocation(LacquerBorer mob) { return SKIN; }
    @Override public void render(LacquerBorer mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var face=mob.face();
        float lift=mob.isAddedToLevel()?mob.lip(partial):.75f;
        pose.pushPose();
        if (face!=null) {
            pose.translate(0,LacquerBorer.HEIGHT*.5,0);
            pose.mulPose(Axis.YP.rotationDegrees(180-face.toYRot()));
            pose.translate(0,0,LacquerBorer.WIDTH*.5+.002);
            pose.mulPose(Axis.XP.rotationDegrees(90-lift*5));
        } else {
            pose.translate(0,.004+.024*lift,0);
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(lift*11));
            pose.scale(-1,-1,1);
        }
        LacquerBorerParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),
                mob.tickCount+partial+mob.getId()%17,lift,light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
