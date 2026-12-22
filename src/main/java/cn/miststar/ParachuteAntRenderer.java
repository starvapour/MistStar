package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.ParachuteAntGeometry.*;

final class ParachuteAntRenderer extends EntityRenderer<ParachuteAnt> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(BODY_TEXTURE), SILK=ResourceLocation.parse(SILK_TEXTURE);
    private static final float SIZE=2.25f;
    private final ModelPart root=ParachuteAntParts.bake();

    ParachuteAntRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.075f;
    }
    @Override public ResourceLocation getTextureLocation(ParachuteAnt ant) { return SKIN; }

    @Override public void render(ParachuteAnt ant,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (ant.isInvisible()) return;
        boolean preview=!ant.isAddedToLevel();
        float age=ant.tickCount+partial;
        float released=preview?-1:ant.detached(partial);
        float open=preview?1:ant.canopy(partial);
        float walk=preview?0:Mth.clamp(ant.walkAnimation.speed(partial)*3,0,1);
        int overlay=LivingEntityRenderer.getOverlayCoords(ant,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(SIZE,-SIZE,SIZE);
        ParachuteAntParts.animate(root,age,walk,open);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
        // 伞绳切断后只画一小段脱离轨迹，不创建追踪实体，也不随蚁体一同坠落
        if ((preview || entityRenderDispatcher.distanceToSqr(ant)<32*32) && (open>0 || released>=0 && released<32)) {
            var eye=entityRenderDispatcher.camera.getPosition().subtract(ant.getPosition(partial));
            float shrink=1;
            pose.pushPose();
            if (released>=0) {
                open=1;
                shrink=1-Mth.clamp((released-12)/20,0,1);
                var drift=ant.wind().scale(released*.085).add(0,.043*released+.002*released*released,0);
                var offset=ant.releasedAt().add(drift).subtract(ant.getPosition(partial));
                pose.translate(offset.x,offset.y,offset.z);
                eye=eye.subtract(offset);
                yaw=(float)(Math.atan2(-drift.x,drift.z)*180/Math.PI);
            }
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.scale(SIZE*shrink,-SIZE*shrink,SIZE*shrink);
            var local=eye.yRot((float)Math.toRadians(yaw-180));
            var view=preview?new Vec(0,-.35f,-1):new Vec((float)local.x,(float)-local.y,(float)local.z);
            ParachuteAntParts.drawSilk(pose,buffers.getBuffer(RenderType.entityTranslucent(SILK)),view,age,open,
                    .42f*Mth.sin(age*.12f+ant.getId()),light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        super.render(ant,yaw,partial,pose,buffers,light);
    }
}
