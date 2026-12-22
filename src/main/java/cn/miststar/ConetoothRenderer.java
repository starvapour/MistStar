package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class ConetoothRenderer extends EntityRenderer<Conetooth> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/conetooth_cave_fish.png");
    private final Map<Integer,List<ConetoothCaveFishGeometry.Face>> poses=new HashMap<>();

    ConetoothRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Conetooth fish) { return SKIN; }
    @Override public void render(Conetooth fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        int phase=fish.isAddedToLevel()?fish.tickCount%30:0;
        var mesh=poses.computeIfAbsent(phase,k->ConetoothCaveFishParts.visual(k*5,.65));
        ConetoothCaveFishParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),mesh,light,LivingEntityRenderer.getOverlayCoords(fish,0));
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
