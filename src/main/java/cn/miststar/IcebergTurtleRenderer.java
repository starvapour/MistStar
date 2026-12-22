package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class IcebergTurtleRenderer extends EntityRenderer<IcebergTurtle> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(IcebergTurtleMesh.TEXTURE);
    private final IcebergTurtleMesh shell=new IcebergTurtleMesh();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(IcebergTurtle.TYPE.get(),IcebergTurtleRenderer::new);
    }

    private IcebergTurtleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.88f;
    }

    @Override public ResourceLocation getTextureLocation(IcebergTurtle mob) { return SKIN; }

    @Override public void render(IcebergTurtle mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=mob.getScale();
        pose.scale(-scale,-scale,scale);
        float paddle=mob.isInWater() || !mob.isAddedToLevel()?1:0;
        shell.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(mob,0),mob.tickCount+partial,paddle);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
