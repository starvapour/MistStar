package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class GhostMouseRenderer extends EntityRenderer<GhostMouse> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/glide_ghost_mouse.png");
    private final ModelPart root=GlideGhostMouseParts.bake();
    GhostMouseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.16f;
    }
    @Override public ResourceLocation getTextureLocation(GhostMouse mob) { return SKIN; }
    @Override public void render(GhostMouse mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float glide=!mob.isAddedToLevel() || mob.mode()==GhostMouse.GLIDE?1:0;
        float swim=mob.mode()==GhostMouse.SWIM?1:0;
        boolean crawling=mob.isAddedToLevel() && mob.mode()==GhostMouse.CRAWL;
        pose.translate(0,mob.mode()==GhostMouse.CLING?.24:.135,0);
        if (crawling) pose.mulPose(Axis.XP.rotation(-1.51f));
        GlideGhostMouseParts.animate(root,age,glide,swim);
        pose.scale(1,-1,1);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        GlideGhostMouseParts.renderMembranes(pose,buffers.getBuffer(GlideGhostMouseParts.membraneRenderType(SKIN)),
                light,overlay,age,glide,swim);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
