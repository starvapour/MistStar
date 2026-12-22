package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class NeedleParasiteRenderer extends EntityRenderer<NeedleParasite> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/needle_tree_parasite.png");
    NeedleParasiteRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override public ResourceLocation getTextureLocation(NeedleParasite e) { return SKIN; }

    @Override public void render(NeedleParasite e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        boolean preview=!e.isAddedToLevel();
        pose.pushPose();
        if (preview || e.attached()) {
            pose.mulPose(Axis.YP.rotationDegrees(preview?-yaw:-e.face().toYRot()));
            pose.translate(0,e.getBbHeight()*.5,preview?0:-e.getBbWidth()*.5+.002);
            pose.mulPose(Axis.XP.rotationDegrees(180));
        } else {
            pose.translate(0,.004,0);
            pose.mulPose(Axis.XP.rotationDegrees(90));
        }
        float hurt=Math.max(0,e.hurtTime-partial)/10;
        pose.scale(1,1,1-.55f*hurt);
        float pulse=preview?1:0;
        if (!preview && e.attached()) {
            double d2=entityRenderDispatcher.distanceToSqr(e);
            pulse=(float)Math.clamp((12*12-d2)/(12*12-10*10),0,1);
        }
        NeedleTreeParasiteParts.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(e,0),e.tickCount+partial,pulse);
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
