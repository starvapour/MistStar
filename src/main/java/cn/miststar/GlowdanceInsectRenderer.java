package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GlowdanceInsectRenderer extends EntityRenderer<GlowdanceInsect> {
    private static final ResourceLocation BASE=ResourceLocation.parse("miststar:textures/entity/glowdance_insect.png");
    private static final ResourceLocation GLOW=ResourceLocation.parse("miststar:textures/entity/glowdance_insect_glow.png");
    private final ModelPart body=GlowdanceInsectParts.bake();
    private final ModelPart lantern=GlowdanceInsectParts.bakeGlow();
    GlowdanceInsectRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(GlowdanceInsect mob) { return BASE; }
    @Override public void render(GlowdanceInsect mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean preview=!mob.isAddedToLevel();
        float age=(preview?mob.level().getGameTime()%24000:mob.tickCount)+partial;
        float pulse=preview?.66f:mob.pulse(partial);
        float flight=preview || mob.dark()?1:.57f;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        GlowdanceInsectParts.animate(body,age,flight);
        body.render(pose,buffers.getBuffer(RenderType.entityTranslucent(BASE)),light,overlay);
        if (pulse>.01f) {
            GlowdanceInsectParts.animateGlow(lantern,age,flight,GlowdanceInsectParts.Flash.ON);
            int color=(Math.round(pulse*240)<<24)|0xffffff;
            lantern.render(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)),LightTexture.FULL_BRIGHT,overlay,color);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
