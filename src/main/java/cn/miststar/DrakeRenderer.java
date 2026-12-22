package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.GeothermalDrakeGeometry.*;

final class DrakeRenderer extends EntityRenderer<GeothermalDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/geothermal_drake.png");
    private static final ResourceLocation GLOW=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/geothermal_drake_glow.png");
    private final GeothermalDrakeParts model=new GeothermalDrakeParts();

    DrakeRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=1.3f;
    }
    @Override public ResourceLocation getTextureLocation(GeothermalDrake mob) { return SKIN; }
    @Override public void render(GeothermalDrake mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int display=mob.isAddedToLevel() ? mob.display() : 10;
        float age=mob.tickCount+partial;
        model.pose(display,age);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,FLOOR*VISUAL_SCALE/16,0);
        pose.scale(-VISUAL_SCALE,-VISUAL_SCALE,VISUAL_SCALE);
        model.root.render(pose,buffers.getBuffer(RenderType.entityCutout(SKIN)),light,overlay);
        int alpha=Math.round(255*(.68f+.26f*Mth.sin(age*.14f)));
        model.root.render(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW,false)),
                LightTexture.FULL_BRIGHT,overlay,(alpha<<24)|0xffffff);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
