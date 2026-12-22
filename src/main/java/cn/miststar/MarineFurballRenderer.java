package cn.miststar;

import cn.miststar.client.model.MarineFurballModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class MarineFurballRenderer extends EntityRenderer<MarineFurball> {
    private static final ResourceLocation GREEN=ResourceLocation.parse("miststar:textures/entity/marine_furball.png");
    private static final ResourceLocation VIOLET=ResourceLocation.parse("miststar:textures/entity/marine_furball_tide.png");
    private final MarineFurballModel<MarineFurball> model=new MarineFurballModel<>(MarineFurballModel.createBodyLayer().bakeRoot());
    MarineFurballRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(MarineFurball mob) { return mob.tide()?VIOLET:GREEN; }
    @Override public void render(MarineFurball mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        pose.translate(0,-22.45f/16,0);
        model.setupAnim(mob,0,0,mob.tickCount+partial,0,0);
        model.renderToBuffer(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob))),light,
                LivingEntityRenderer.getOverlayCoords(mob,0),-1);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
