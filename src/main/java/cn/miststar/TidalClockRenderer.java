package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;

final class TidalClockRenderer<T extends Mob> extends EntityRenderer<T> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/radiant_sea_scorpion.png");
    private static final ResourceLocation GLOW=ResourceLocation.parse("miststar:textures/entity/radiant_sea_scorpion_emissive.png");
    private static final ResourceLocation BASE=ResourceLocation.parse(TimewheelColonyGeometry.BASE);
    private static final ResourceLocation MARK=ResourceLocation.parse(TimewheelColonyGeometry.MARK);
    private final RadiantSeaScorpionParts parts;
    // All specimens use the same clock. Share one mesh per five world ticks.
    private static TimewheelColonyGeometry.State frame;
    private static int last=-1;
    TidalClockRenderer(EntityRendererProvider.Context ctx,boolean host) {
        super(ctx);
        parts=host?new RadiantSeaScorpionParts():null;
    }
    @Override public ResourceLocation getTextureLocation(T mob) { return parts==null?BASE:BODY; }
    private static void disc(PoseStack pose,MultiBufferSource buffers,long time,int light,int overlay) {
        int phase=Timewheel.phase(time);
        if (last!=phase/5) {
            last=phase/5;
            frame=TimewheelColonyGeometry.sample(phase,.18f,Timewheel.visible(time),phase>=12000);
        }
        TimewheelColonyParts.draw(pose,buffers,BASE,MARK,frame,light,overlay);
    }
    @Override public void render(T mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob instanceof RadiantScorpion scorpion) {
            float age=mob.tickCount+partial;
            float shelter=scorpion.hiding()?1:0;
            float walk=mob.isAddedToLevel()?Math.clamp(mob.walkAnimation.speed(partial)*16,0,1):.72f;
            pose.scale(1,-1,1);
            parts.animate(age,walk,shelter);
            parts.shell.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
            float alpha=1-Math.clamp((mob.deathTime+partial)/20f,0,1);
            if (alpha>0) {
                parts.glow.render(pose,buffers.getBuffer(RenderType.entityTranslucent(GLOW)),LightTexture.FULL_BRIGHT,
                        overlay,Math.round(alpha*255)<<24|0xffffff);
            }
            if (scorpion.host() || !mob.isAddedToLevel()) {
                pose.translate(0,-.038+.016*shelter,.016);
                pose.mulPose(Axis.XP.rotationDegrees(180));
                pose.scale(.23f,.23f,.23f);
                disc(pose,buffers,mob.level().getDayTime(),light,overlay);
            }
        } else {
            pose.translate(0,.052,0);
            pose.scale(1,-1,1);
            disc(pose,buffers,mob.level().getDayTime(),light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
