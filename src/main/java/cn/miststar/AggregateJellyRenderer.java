package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class AggregateJellyRenderer extends EntityRenderer<AggregateJelly> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(AggregateJellyfishGeometry.TEXTURE);
    AggregateJellyRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(AggregateJelly mob) { return SKIN; }

    @Override public void render(AggregateJelly mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        if(mob.inspecting())pose.translate(0,.875,0);
        else pose.translate(0,1.24,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(1,-1,1);
        var eye=pose.last().pose().getRow(2,new org.joml.Vector4f());
        var dir=new AggregateJellyfishGeometry.Vec(eye.x,eye.y,eye.z);
        AggregateJellyfishParts.draw(pose,buffers.getBuffer(RenderType.entityTranslucent(SKIN)),dir,
                mob.tickCount+partial,mob.tense()?1:.55f,mob.inspecting(),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
