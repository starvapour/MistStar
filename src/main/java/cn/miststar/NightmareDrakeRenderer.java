package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class NightmareDrakeRenderer extends EntityRenderer<NightmareDrake> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/nightmare_drake.png");
    private final ModelPart root=NightmareDrakeDisplay.layer().bakeRoot();
    private final NightmareDrakeDisplay rig=new NightmareDrakeDisplay(root);
    NightmareDrakeRenderer(EntityRendererProvider.Context c) { super(c);shadowRadius=.87f; }
    @Override public ResourceLocation getTextureLocation(NightmareDrake e) { return SKIN; }
    @Override public void render(NightmareDrake e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        stack.translate(0,NightmareDrakeGeometry.LIFT-NightmareDrake.BASE,-NightmareDrakeGeometry.OFFSET*NightmareDrakeGeometry.UNIT);
        stack.scale(1,-1,1);
        rig.pose(e.cycle(partial),e.charge());
        root.render(stack,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(e,0));
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
}
