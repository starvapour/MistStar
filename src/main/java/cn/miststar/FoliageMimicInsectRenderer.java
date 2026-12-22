package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class FoliageMimicInsectRenderer extends EntityRenderer<FoliageMimicInsect> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/foliage_mimic_insect.png");
    private final ModelPart root=FoliageMimicInsectParts.bake();
    FoliageMimicInsectRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.10f;}
    @Override public ResourceLocation getTextureLocation(FoliageMimicInsect mob){return SKIN;}
    @Override public void render(FoliageMimicInsect mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial+mob.getId()%29;
        float opening=mob.spread(partial);
        FoliageMimicInsectParts.animate(root,opening*(.88f+.12f*(float)Math.sin(age*2.3)));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
