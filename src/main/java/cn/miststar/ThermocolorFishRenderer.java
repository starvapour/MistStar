package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class ThermocolorFishRenderer extends EntityRenderer<ThermocolorFish> {
    private static final ResourceLocation[] SKINS=new ResourceLocation[9];
    private static final float[] CENTERS={-12,-5,-4,-4,1.5f,5,7.5f,10,12.5f,12.5f};
    private final ModelPart model=ThermocolorFishGeometry.bake();
    private final ModelPart port=model.getChild("port"), star=model.getChild("star");
    private final ModelPart shank=model.getChild("shank"), wrist=shank.getChild("wrist"), fork=wrist.getChild("fork");
    private final ModelPart[] bands={model.getChild("head"),model.getChild("chest"),port,star,
            model.getChild("saddle"),shank,wrist,fork,fork.getChild("upper"),fork.getChild("lower")};

    static {
        for (int i=0;i<SKINS.length;i++) SKINS[i]=ResourceLocation.parse("miststar:textures/entity/thermocolor_fish_"+i+".png");
    }
    ThermocolorFishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(ThermocolorFish fish) { return SKINS[fish.shade()]; }
    @Override public void render(ThermocolorFish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        float phase=((fish.tickCount+(fish.isAddedToLevel()?fish.getId():0))%36+partial)*(Mth.TWO_PI/36);
        model.yRot=.045f*Mth.sin(phase);
        shank.yRot=.17f*Mth.sin(phase-.7f);
        wrist.yRot=.22f*Mth.sin(phase-1.4f);
        fork.yRot=.29f*Mth.sin(phase-2.1f);
        port.yRot=.45f+.15f*Mth.sin(phase);
        port.zRot=-.32f-.24f*Mth.cos(phase);
        star.yRot=-port.yRot;
        star.zRot=-port.zRot;
        // 两套贴图坐标共用同一骨架，受扰时仅切换波峰所在部位的色斑
        float sweep=-15+3.6f*(fish.flashAge()+partial);
        for (int i=0;i<bands.length;i++) {
            boolean pulse=Math.abs(CENTERS[i]-sweep)<4;
            bands[i].getChild("rest").visible=!pulse;
            bands[i].getChild("flash").visible=pulse;
        }
        float scale=.59f*fish.getScale();
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-scale,-scale,scale);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fish))),light,
                LivingEntityRenderer.getOverlayCoords(fish,0));
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
