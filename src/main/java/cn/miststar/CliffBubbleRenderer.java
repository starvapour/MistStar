package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CliffBubbleRenderer extends EntityRenderer<CliffBubble> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/cliff_bubble.png");
    CliffBubbleRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(CliffBubble bubble) { return SKIN; }
    @Override public void render(CliffBubble bubble,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (bubble.isInvisible()) return;
        boolean live=bubble.isAddedToLevel();
        pose.pushPose();
        pose.translate(0,bubble.getBbHeight()*.5,0);
        if (live) {
            pose.mulPose(Axis.YP.rotationDegrees(-bubble.wall().toYRot()));
            pose.translate(0,0,bubble.getBbWidth()*.5);
        } else pose.translate(0,0,.0185);
        pose.scale(-1,-1,1);
        float press=live?bubble.pressure(partial):Math.max(0,(float)Math.sin((bubble.tickCount+partial)*.075));
        CliffBubbleParts.renderShell(pose,buffers.getBuffer(CliffBubbleParts.shellRenderType(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(bubble,0),press);
        pose.popPose();
        super.render(bubble,yaw,partial,pose,buffers,light);
    }
}
