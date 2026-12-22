package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

final class KnotfishRenderer extends EntityRenderer<Knotfish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(KnotfishMesh.TEXTURE);
    private final KnotfishGeometry.Snapshot[] poses=new KnotfishGeometry.Snapshot[44];
    KnotfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Knotfish fish) { return SKIN; }
    @Override public void render(Knotfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        int wrap=fish.wrap();
        int phase=wrap==0?Math.floorMod(fish.tickCount+fish.getId(),32):0;
        int key=phase+(wrap>0?31+wrap:0);
        if (poses[key]==null) poses[key]=KnotfishGeometry.frame(wrap/12f,phase*4,1);
        float t=Math.min(1,wrap/6f),free=1-t*t*(3-2*t);
        float scale=fish.getScale();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw-18.7f));
        pose.scale(scale,scale,scale);
        if (wrap>=6) {
            var rock=fish.isAddedToLevel()?fish.level().getBlockState(fish.blockPosition().below()):Blocks.STONE.defaultBlockState();
            pose.pushPose();
            pose.translate(-.03125,0,-.03125);
            pose.scale(.0625f,.116f,.0625f);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(rock,pose,buffers,light,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.translate(20.3*free*.013,.06-1.55*.013,-5.25*free*.013);
        KnotfishMesh.drawFrame(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(fish,0),poses[key]);
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
}
