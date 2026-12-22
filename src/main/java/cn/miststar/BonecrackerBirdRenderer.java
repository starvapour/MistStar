package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

final class BonecrackerBirdRenderer extends EntityRenderer<BonecrackerBird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(BonecrackerBirdGeometry.TEXTURE);
    private final ItemRenderer items;
    private final ItemStack bone=new ItemStack(Items.BONE);

    BonecrackerBirdRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items=ctx.getItemRenderer();
        shadowRadius=.21f;
    }
    @Override public ResourceLocation getTextureLocation(BonecrackerBird mob) { return SKIN; }
    @Override public void render(BonecrackerBird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.isBaby()) pose.scale(.55f,.55f,.55f);
        pose.translate(0,.055,0);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        if (mob.pecking()) {
            pose.pushPose();
            pose.translate(.08,.04,-.327);
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
            pose.scale(.31f,.31f,.31f);
            items.renderStatic(bone,ItemDisplayContext.FIXED,light,overlay,pose,buffers,mob.level(),0);
            pose.popPose();
        }
        pose.scale(-1,-1,1);
        BonecrackerBirdParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),mob.tickCount+partial,
                mob.pecking(),mob.isAddedToLevel() && !mob.onGround(),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
