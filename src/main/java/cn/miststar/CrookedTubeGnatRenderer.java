package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CrookedTubeGnatRenderer extends EntityRenderer<CrookedTubeGnat> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/crooked_tube_gnat.png");
    private final ModelPart shell=CrookedTubeGnatParts.bake(false), film=CrookedTubeGnatParts.bake(true);
    CrookedTubeGnatRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.035f;}
    @Override public ResourceLocation getTextureLocation(CrookedTubeGnat mob){return SKIN;}
    @Override public void render(CrookedTubeGnat mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        float phase=(mob.tickCount+partial)*.39f+(mob.getId()%13)*.13f;
        float bank=(float)Math.sin(phase*.92f)*.16f;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        CrookedTubeGnatParts.animate(shell,phase,bank);
        CrookedTubeGnatParts.animate(film,phase,bank);
        pose.pushPose();
        pose.translate(0,CrookedTubeGnat.LIFT,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        shell.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        film.render(pose,buffers.getBuffer(RenderType.entityTranslucent(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
