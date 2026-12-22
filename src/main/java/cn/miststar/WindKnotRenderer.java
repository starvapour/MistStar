package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class WindKnotRenderer extends EntityRenderer<WindKnot> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/wind_tube_knot.png");
    private static final ResourceLocation LAMINA=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/wind_tube_knot_lamina.png");
    WindKnotRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.48f;
    }
    @Override public ResourceLocation getTextureLocation(WindKnot mob) { return SKIN; }
    @Override public void render(WindKnot mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        float stride=Mth.clamp(mob.walkAnimation.speed(partial)*3,0,1);
        var rotation=mob.isAddedToLevel()?mob.rotation(partial):Axis.XP.rotation(age*.065f);
        float sway=.4f+.6f*stride;
        float height=mob.onGround() && !mob.isPassenger()?WindPlates.support(rotation,age,sway):WindKnot.RADIUS;
        pose.translate(0,height,0);
        pose.mulPose(rotation);
        pose.scale(1,-1,1);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        WindTubeKnotParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),age,sway,light,overlay);
        WindTubeKnotParts.drawMesh(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(LAMINA)),WindPlates.FACES,age,sway,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
