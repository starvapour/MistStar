package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class ShoalSandfishRenderer extends EntityRenderer<ShoalSandfish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/shoal_sandfish.png");
    private final ModelPart model=ShoalSandfishGeometry.bake();
    private final ModelPart port=model.getChild("port"), star=model.getChild("star");
    private final ModelPart stalk=model.getChild("stalk"), fan=stalk.getChild("fan"), ridge=model.getChild("ridge");

    ShoalSandfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(ShoalSandfish fish) { return SKIN; }
    @Override public void render(ShoalSandfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        int mode=fish.mode();
        boolean buried=mode==ShoalSandfish.BURIED, rise=mode==ShoalSandfish.RISE;
        int cycle=mode>=ShoalSandfish.RISE?12:24;
        float phase=((fish.tickCount+(fish.isAddedToLevel()?fish.getId():0))%cycle+partial)*(Mth.TWO_PI/cycle);
        float stroke=buried?0:mode==ShoalSandfish.SWIM?.56f:1;
        model.yRot=stroke*.075f*Mth.sin(phase);
        stalk.yRot=stroke*.32f*Mth.sin(phase-.8f);
        fan.yRot=stroke*.52f*Mth.sin(phase-1.65f);
        ridge.xRot=buried?-.42f:-.08f+.06f*Mth.sin(phase);
        port.yRot=buried?.8f:rise?.12f:.4f+.2f*Mth.sin(phase);
        port.zRot=buried?-.15f:-.3f-.22f*Mth.cos(phase);
        star.yRot=-port.yRot;
        star.zRot=-port.zRot;
        float scale=.15625f*fish.getScale();
        pose.pushPose();
        // 伏沙时只有眼带和背纹露出，出沙升高由实体位移负责
        pose.translate(0,buried?-.012*fish.getScale():fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (rise) pose.mulPose(Axis.XP.rotationDegrees(30));
        pose.scale(-scale,-scale,scale);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fish))),light,
                LivingEntityRenderer.getOverlayCoords(fish,0));
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
