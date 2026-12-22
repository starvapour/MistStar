package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class LongneckRaptorRenderer extends EntityRenderer<LongneckRaptor> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/longneck_raptor.png");
    private final ModelPart root=LongneckRaptorParts.bake();
    LongneckRaptorRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.4f;}
    @Override public ResourceLocation getTextureLocation(LongneckRaptor bird){return SKIN;}
    @Override public void render(LongneckRaptor bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(bird.isInvisible())return;
        float age=bird.tickCount+partial+bird.getId()%33,focus=bird.focus(partial);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        float span=bird.wings(partial);
        if(span<1)focus=span-1;
        if(bird.mode()==LongneckRaptor.ESCAPE && span>=1)pose.mulPose(Axis.ZP.rotation(.04f*(float)Math.sin(age*.48)));
        LongneckRaptorParts.animate(root,age,1,focus,span);
        pose.translate(0,.1,0);
        int overlay=LivingEntityRenderer.getOverlayCoords(bird,0);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        root.render(pose,out,light,overlay);
        LongneckRaptorParts.renderFlexibleSurfaces(pose,out,light,overlay,age,1,focus);
        pose.popPose();
        super.render(bird,yaw,partial,pose,buffers,light);
    }
}
