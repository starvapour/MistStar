package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class AstralEyestalkRenderer extends EntityRenderer<AstralEyestalk> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/astral_eyestalk.png");
    private final AstralEyestalkParts parts=new AstralEyestalkParts();
    AstralEyestalkRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.15f;}
    @Override public ResourceLocation getTextureLocation(AstralEyestalk mob){return SKIN;}
    @Override public void render(AstralEyestalk mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;
        float crawl=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*4,0,1):mob.mode()==AstralEyestalk.CRAWL?.61f:0;
        parts.pose(age,crawl,mob.open(partial),mob.aim(partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        parts.layer(false).render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        parts.layer(true).render(pose,buffers.getBuffer(RenderType.entityTranslucentCull(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
