package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class ShimmerMoteColonyRenderer extends EntityRenderer<ShimmerMoteColony> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/shimmer_mote_colony.png");
    private final ShimmerMoteColonyParts parts=new ShimmerMoteColonyParts();
    ShimmerMoteColonyRenderer(EntityRendererProvider.Context ctx){super(ctx);}
    @Override public ResourceLocation getTextureLocation(ShimmerMoteColony mob){return SKIN;}
    @Override public void render(ShimmerMoteColony mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible() || mob.mode()==ShimmerMoteColony.DOWN)return;
        boolean preview=!mob.isAddedToLevel();
        float scale=mob.getScale();
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.scale(scale,scale,scale);
        parts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),mob.tickCount+partial,mob.spread(partial),
                light,LivingEntityRenderer.getOverlayCoords(mob,0),preview || mob.level().isNight(),
                preview?0:entityRenderDispatcher.distanceToSqr(mob));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
