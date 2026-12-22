package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class WavebladeRenderer extends EntityRenderer<Waveblade> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/woolly_mantid.png");
    private static final ResourceLocation STEEL=ResourceLocation.parse("miststar:textures/entity/waveblade_cutters.png");
    private static final ResourceLocation GLINT=ResourceLocation.parse("miststar:textures/entity/waveblade_cutters_glint.png");
    private final ModelPart model=WavebladeParts.bake(false), blades=WavebladeParts.bake(true);
    WavebladeRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=1.04f; }
    @Override public ResourceLocation getTextureLocation(Waveblade mob) { return BODY; }
    @Override public void render(Waveblade mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean live=mob.isAddedToLevel();
        float phase=live?mob.walkAnimation.position(partial)*.18f+(mob.tickCount+partial)*.016f:(mob.tickCount+partial)*.033f;
        float gait=live?Math.min(1,mob.walkAnimation.speed(partial)*2):.4f;
        float cross=live?mob.cross(partial):.42f,slash=mob.slash(partial);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        WavebladeParts.animate(model,phase,gait,cross,slash,false);
        WavebladeParts.animate(blades,phase,gait,cross,slash,true);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        blades.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(STEEL)),light,overlay);
        if (mob.isAlive() && cross+slash>.2f)
            blades.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(GLINT)),LightTexture.pack(Math.max(11,LightTexture.block(light)),LightTexture.sky(light)),overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
