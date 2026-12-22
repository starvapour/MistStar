package cn.miststar;

import cn.miststar.client.model.LibrarySpiritDisplay;
import cn.miststar.client.model.LibrarySpiritGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class LibrarySpiritRenderer extends EntityRenderer<LibrarySpirit> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(LibrarySpiritDisplay.TEXTURE);
    LibrarySpiritRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(LibrarySpirit spirit) { return SKIN; }
    @Override public void render(LibrarySpirit spirit,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (spirit.isInvisible()) return;
        int mode=spirit.mode();
        var state=mode==LibrarySpirit.GRIP?LibrarySpiritGeometry.Pose.ON_CEILING:LibrarySpiritGeometry.Pose.WATER;
        float size=spirit.getScale();
        int tick=spirit.isAddedToLevel()?spirit.tickCount+spirit.getId():(int)(spirit.level().getGameTime()%24000);
        stack.pushPose();
        // The lowest ventral stud rests 2.352 art units below the shell centre.
        stack.translate(0,(mode==LibrarySpirit.DRY && spirit.onGround()?2.352/64:LibrarySpirit.LIFT)*size,0);
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        stack.scale(size,size,size);
        LibrarySpiritDisplay.draw(stack.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(spirit,0),state,tick,spirit.low(),mode==LibrarySpirit.DRY);
        stack.popPose();
        super.render(spirit,yaw,partial,stack,buffers,light);
    }
}
