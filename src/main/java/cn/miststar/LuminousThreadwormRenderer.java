package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class LuminousThreadwormRenderer extends EntityRenderer<LuminousThreadworm> {
    private static final ResourceLocation BASE=ResourceLocation.parse("miststar:textures/entity/luminous_threadworm.png");
    private static final ResourceLocation MASK=ResourceLocation.parse("miststar:textures/entity/luminous_threadworm_faint.png");
    LuminousThreadwormRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(LuminousThreadworm worm) { return BASE; }
    @Override public void render(LuminousThreadworm worm,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (worm.isInvisible()) return;
        float age=(worm.isAddedToLevel()?worm.tickCount:worm.level().getGameTime()%24000)+partial;
        // Only thicken the subpixel filament at a distance. Preserve length, path and PDA geometry.
        double width=worm.isAddedToLevel()?Math.clamp(Math.sqrt(entityRenderDispatcher.distanceToSqr(worm))/3.2,1,2.5):1;
        var mesh=LuminousThreadwormGeometry.mesh(age,.72f,width);
        int overlay=LivingEntityRenderer.getOverlayCoords(worm,0);
        pose.pushPose();
        pose.translate(0,worm.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(.16f,.16f,.16f);
        LuminousThreadwormParts.renderBody(pose,buffers.getBuffer(RenderType.entityTranslucent(BASE)),light,overlay,mesh);
        int dim=LightTexture.pack(Math.max(7,LightTexture.block(light)),LightTexture.sky(light));
        LuminousThreadwormParts.renderFaintSurface(pose,buffers.getBuffer(RenderType.entityTranslucent(MASK)),dim,overlay,mesh,true,.78f);
        pose.popPose();
        super.render(worm,yaw,partial,pose,buffers,light);
    }
}
