package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class PorcelainFurBeastRenderer extends EntityRenderer<PorcelainFurBeast> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/porcelain_fur_beast.png");
    private static final ResourceLocation SUN=ResourceLocation.parse("miststar:textures/entity/porcelain_fur_beast_sun.png");
    private final ModelPart root=PorcelainFurBeastParts.bake();
    PorcelainFurBeastRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=1.16f;}
    @Override public ResourceLocation getTextureLocation(PorcelainFurBeast mob){return mob.basking()?SUN:SKIN;}
    @Override public void render(PorcelainFurBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;
        float speed=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*3.5f,0,1):0;
        float phase=mob.isAddedToLevel()?mob.walkAnimation.position(partial)*8.3f+age*.16f:age*.48f;
        PorcelainFurBeastParts.applyVisualPose(root,phase,speed,mob.sunning(partial),mob.calm(partial),mob.caution(partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob))),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
