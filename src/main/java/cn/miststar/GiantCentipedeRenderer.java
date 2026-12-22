package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class GiantCentipedeRenderer extends EntityRenderer<GiantCentipede> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse(GiantCentipedeGeometry.TEXTURE);
    GiantCentipedeRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.29f;}
    @Override public ResourceLocation getTextureLocation(GiantCentipede mob){return TEXTURE;}
    @Override public void render(GiantCentipede mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if (mob.isInvisible()) return;
        pose.pushPose();
        float angle=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(180-angle));
        pose.scale(1,-1,1);
        GiantCentipedeParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                (mob.tickCount+partial)*2.25f,mob.raised(partial),mob.swimming(partial),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
