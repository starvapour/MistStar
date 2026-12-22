package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

final class BonecrackerBirdRenderer extends EntityRenderer<BonecrackerBird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/bonecracker_bird.png");
    private final ItemRenderer items;
    private final ItemStack bone=new ItemStack(Items.BONE);
    private final BonecrackerBirdGeometry rig=new BonecrackerBirdGeometry();
    private final RaptorModel model=new RaptorModel(rig);

    BonecrackerBirdRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items=ctx.getItemRenderer();
        shadowRadius=.21f;
    }

    @Override public ResourceLocation getTextureLocation(BonecrackerBird mob) { return SKIN; }

    @Override public void render(BonecrackerBird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean meal=mob.pecking();
        draw(mob,yaw,mob.tickCount+partial,meal,!meal && mob.isAddedToLevel() && !mob.onGround(),pose,buffers,light);
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    void renderFlight(BonecrackerBird mob,float age,PoseStack pose,MultiBufferSource buffers,int light) {
        draw(mob,0,age,false,true,pose,buffers,light);
    }

    private void draw(BonecrackerBird mob,float yaw,float age,boolean meal,boolean flight,
                      PoseStack pose,MultiBufferSource buffers,int light) {
        rig.animate(age,meal,flight);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.isBaby()) pose.scale(.55f,.55f,.55f);
        if (meal) {
            pose.pushPose();
            pose.translate(-1.8f/24,1.6f/24,-9.6f/24);
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
            pose.scale(.31f,.31f,.31f);
            items.renderStatic(bone,ItemDisplayContext.FIXED,light,overlay,pose,buffers,mob.level(),0);
            pose.popPose();
        }
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
    }
}
