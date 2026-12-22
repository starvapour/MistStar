package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.CascadeBarMouthGeometry.*;

final class CascadeBarMouthRenderer extends EntityRenderer<CascadeBarMouth> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private final State[][] cache=new State[2][CYCLE/2];
    CascadeBarMouthRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(CascadeBarMouth mob) { return SKIN; }
    @Override public void render(CascadeBarMouth mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean closed=mob.mode()==CascadeBarMouth.CLOSED || mob.isAddedToLevel() && !mob.isInWater() && mob.mode()!=CascadeBarMouth.LEAP;
        int mode=closed?1:0;
        int frame=Math.floorMod(mob.tickCount+mob.getId(),CYCLE)/2;
        if (cache[mode][frame]==null) {
            cache[mode][frame]=sample(frame*2,closed?0:1,mode,!closed);
        }
        var state=cache[mode][frame];
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (!closed) pose.mulPose(Axis.XP.rotationDegrees(30));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        CascadeBarMouthParts.drawSkin(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),state,light,overlay);
        if (!closed) CascadeBarMouthParts.drawMouthStars(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),state,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
