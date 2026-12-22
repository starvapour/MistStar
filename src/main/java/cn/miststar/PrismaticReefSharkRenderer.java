package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.PrismaticReefSharkGeometry.*;

final class PrismaticReefSharkRenderer extends EntityRenderer<PrismaticReefShark> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private static final ResourceLocation RUBY=ResourceLocation.parse("miststar:textures/entity/prismatic_reef_shark_ruby.png");
    private final State[][] cache=new State[2][CYCLE/2];
    PrismaticReefSharkRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(PrismaticReefShark mob) {
        return mob.mode()==PrismaticReefShark.STRIKE?RUBY:SKIN;
    }
    @Override public void render(PrismaticReefShark mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean surge=mob.mode()==PrismaticReefShark.STRIKE;
        int mode=surge?1:0;
        int frame=Math.floorMod((mob.tickCount+mob.getId())*(surge?2:1),CYCLE)/2;
        if (cache[mode][frame]==null) cache[mode][frame]=sample(frame*2,surge?1:.45f);
        var eye=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(mob.getBoundingBox().getCenter()).yRot((float)Math.toRadians(yaw-180)).normalize();
        var observer=new Vec((float)-eye.x,(float)-eye.y,(float)eye.z);
        float wave=.5f+.5f*(float)Math.sin((mob.level().getGameTime()+partial)*.11);
        float signal=mob.mode()==PrismaticReefShark.PATROL?.14f:1f;
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        PrismaticReefSharkParts.drawFrame(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob))),
                cache[mode][frame],new Vec(.34f,-.91f,-.24f),observer,signal,wave,light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
