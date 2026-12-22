package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class EchoBasinWhaleRenderer extends EntityRenderer<EchoBasinWhale> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/echo_basin_whale.png");
    private static final ResourceLocation CALF=ResourceLocation.parse("miststar:textures/entity/echo_basin_whale_juvenile.png");
    private final Map<Integer,List<EchoBasinWhaleGeometry.Face>> frames=new HashMap<>();

    EchoBasinWhaleRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(EchoBasinWhale whale) { return whale.isBaby()?CALF:SKIN; }
    @Override public void render(EchoBasinWhale whale,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (whale.isInvisible()) return;
        boolean calf=whale.isBaby();
        int frame=calf?40+Math.floorMod(whale.tickCount+whale.getId(),96)/3:Math.floorMod(whale.tickCount+whale.getId(),160)/4;
        var mesh=frames.computeIfAbsent(frame,k->k>=40?EchoBasinCalfGeometry.visual((k-40)*3):EchoBasinWhaleParts.visual(k*4,1));
        pose.pushPose();
        pose.translate(0,whale.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float size=(calf?5.1f:EchoBasinWhaleGeometry.ADULT_SCALE)*whale.getScale();
        pose.scale(-size,-size,size);
        EchoBasinWhaleParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(whale))),mesh,light,
                LivingEntityRenderer.getOverlayCoords(whale,0));
        pose.popPose();
        super.render(whale,yaw,partial,pose,buffers,light);
    }
}
