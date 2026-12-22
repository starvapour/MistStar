package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class BorderlandWispRenderer extends EntityRenderer<BorderlandWisp> {
    private static final ResourceLocation BODY=ResourceLocation.parse(BorderlandWispGeometry.BODY);
    private static final ResourceLocation LOCAL=ResourceLocation.parse(BorderlandWispGeometry.LOCAL);
    BorderlandWispRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(BorderlandWisp mob) { return BODY; }
    @Override public void render(BorderlandWisp mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean live=mob.isAddedToLevel();
        double distance=live?entityRenderDispatcher.distanceToSqr(mob):0;
        float age=mob.tickCount+partial+mob.getId()%97;
        var frame=BorderlandWispGeometry.sample(age,live?mob.shape(partial):1,distance>40*40?4:distance>20*20?2:1);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,BorderlandWisp.HEIGHT*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        BorderlandWispParts.draw(pose,buffers.getBuffer(RenderType.entityTranslucent(BODY)),frame,false,light,overlay);
        BorderlandWispParts.draw(pose,buffers.getBuffer(RenderType.entityTranslucent(LOCAL)),frame,true,LightTexture.FULL_BRIGHT,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
