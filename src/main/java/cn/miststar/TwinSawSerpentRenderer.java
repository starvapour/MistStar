package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class TwinSawSerpentRenderer extends EntityRenderer<TwinSawSerpent> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/twin_saw_serpent.png");
    private final ModelPart model=TwinSawSerpentParts.bake();
    TwinSawSerpentRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.17f;
    }
    @Override public ResourceLocation getTextureLocation(TwinSawSerpent mob) { return SKIN; }
    @Override public void render(TwinSawSerpent mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean preview=!mob.isAddedToLevel(),second=mob.second();
        float age=(mob.tickCount+partial)*.25f+mob.walkAnimation.position(partial)*4;
        float weave=preview?0:mob.curve(partial);
        if (mob.stance()==TwinSawSerpent.DORMANT) age*=.15f;
        var out=buffers.getBuffer(TwinSawSerpentParts.tubeRenderType(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        for (int i=0;i<(preview?2:1);i++) {
            boolean right=preview?i==1:second;
            pose.pushPose();
            if (preview) pose.translate(right?.16:-.16,0,0);
            TwinSawSerpentParts.animate(model,age,weave,!right,right);
            TwinSawSerpentParts.renderTubes(pose,out,light,overlay,age,weave,!right,right);
            model.render(pose,out,light,overlay);
            pose.popPose();
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
