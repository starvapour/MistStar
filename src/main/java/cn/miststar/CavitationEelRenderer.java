package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CavitationEelRenderer extends EntityRenderer<CavitationEel> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(CavitationEelMesh.TEXTURE);
    CavitationEelRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(CavitationEel eel) { return SKIN; }
    @Override public void render(CavitationEel eel,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (eel.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,eel.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float tilt=(float)Math.toRadians(-eel.getViewXRot(partial));
        boolean fast=eel.mode()==CavitationEel.BURST;
        boolean glide=eel.mode()==CavitationEel.GLIDE;
        float phase=(eel.tickCount+partial)*.24f;
        CavitationEelMesh.render(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(eel,0),phase,glide?1:fast?0:.22f,fast?1:glide?.65f:0,tilt,false);
        pose.popPose();
        super.render(eel,yaw,partial,pose,buffers,light);
    }
}
