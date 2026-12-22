package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CannonLobeFishRenderer extends EntityRenderer<CannonLobeFish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(CannonLobeFishGeometry.TEXTURE);
    private final CannonLobeFishGeometry.Pose[] poses=new CannonLobeFishGeometry.Pose[CannonLobeFishGeometry.CYCLE];

    CannonLobeFishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(CannonLobeFish fish) { return SKIN; }
    @Override public void render(CannonLobeFish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        int phase=Math.floorMod(fish.tickCount,poses.length);
        if (poses[phase]==null) poses[phase]=CannonLobeFishGeometry.sample(phase);
        CannonLobeFishParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),poses[phase],phase,
                fish.firedLobe(),light,LivingEntityRenderer.getOverlayCoords(fish,0));
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
