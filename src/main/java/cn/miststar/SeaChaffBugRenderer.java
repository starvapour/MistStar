package cn.miststar;

import cn.miststar.client.model.SeaChaffBugDisplay;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SeaChaffBugRenderer extends EntityRenderer<SeaChaffBug> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(SeaChaffBugDisplay.TEXTURE);
    SeaChaffBugRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.15f; }
    @Override public ResourceLocation getTextureLocation(SeaChaffBug mob) { return SKIN; }
    @Override public void render(SeaChaffBug mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        boolean walking=mob.preview()==0 || (mob.onGround() && mob.walkAnimation.speed(partial)>.015f);
        int state=mob.laying()?2:walking?1:0;
        float frame=state==2?age*1.4f:state==0?age*.68f:mob.preview()==0?age*3:mob.walkAnimation.position(partial)*32;
        float size=SeaChaffBug.SIZE*mob.getScale();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(size,size,size);
        SeaChaffBugDisplay.render(pose,buffers.getBuffer(RenderType.entityCutout(SKIN)),frame,state,light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
