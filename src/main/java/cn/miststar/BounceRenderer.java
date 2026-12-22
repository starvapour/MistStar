package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class BounceRenderer extends EntityRenderer<BounceMimic> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("miststar:textures/entity/black_bounce_mimic.png");
    private static final java.util.List<java.util.List<BlackBounceMimicParts.Surface>> SHAPES=java.util.stream.IntStream.rangeClosed(0,8)
            .mapToObj(i->BlackBounceMimicParts.bake(i/8.)).toList();
    BounceRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius=.22f; }
    @Override public ResourceLocation getTextureLocation(BounceMimic mob) { return TEXTURE; }
    @Override public void render(BounceMimic mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        if (mob.waiting()) {
            pose.translate(-.5,mob.getBbHeight(),.5);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Shore.block(Clearspace.LEAVES).defaultBlockState(),
                    pose,buffers,light,overlay);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.scale(1,-1,1);
            float elapsed=5-mob.compression+partial;
            double amount=mob.compression==0?0:Math.max(0,1-Math.abs(elapsed-1.3)/3.7);
            if (!mob.isAddedToLevel()) {
                var state=BlackBounceMimicGeometry.state(((mob.tickCount+partial)%36)/36);
                pose.translate(0,.065-state.height()*.039,0);
                amount=state.squash();
            }
            if (mob.winding()) {
                pose.translate(0,-.35,0);
                pose.mulPose(Axis.ZP.rotationDegrees((mob.tickCount+partial)*45));
                pose.translate(0,.35,0);
            }
            BlackBounceMimicParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                    SHAPES.get((int)Math.round(amount*8)),light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
