package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SandFilterRenderer extends EntityRenderer<SandFilter> {
    private final ModelPart root=SandFilterMolluskParts.bake();
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/sand_filter_mollusk.png");
    SandFilterRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.6f; }
    @Override public ResourceLocation getTextureLocation(SandFilter mob) { return SKIN; }
    @Override public void render(SandFilter mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        if (mob.isAddedToLevel()) pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float age=mob.tickCount+partial;
        pose.scale(1,-1,1);
        if (!mob.isAddedToLevel()) {
            double sideways=Math.abs(Math.sin(Math.PI*SandFilterMolluskGeometry.phase(mob.roll(partial))));
            pose.translate(0,.56*sideways,0);
        }
        SandFilterMolluskParts.animate(root,age,mob.roll(partial));
        root.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
