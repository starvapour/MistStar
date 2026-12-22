package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class ThornfruitRenderer extends EntityRenderer<Thornfruit> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(FloatingThornfruitGeometry.TEXTURE);
    ThornfruitRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Thornfruit fruit) { return SKIN; }

    @Override public void render(Thornfruit fruit,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fruit.isInvisible() || !fruit.isAlive()) return;
        pose.pushPose();
        pose.translate(0,.36,0);
        float elapsed=fruit.swelling()==0?0:Math.min(Thornfruit.BURST_TICKS,fruit.swelling()-1+partial);
        float size=1+elapsed*.047f;
        pose.scale(size,size,size);
        FloatingThornfruitParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),
                fruit.tickCount+partial,elapsed,light,LivingEntityRenderer.getOverlayCoords(fruit,0));
        pose.popPose();
        super.render(fruit,yaw,partial,pose,buffers,light);
    }
}
