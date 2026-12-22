package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

final class KnotfishRenderer extends EntityRenderer<Knotfish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(KnotfishMesh.TEXTURE);
    private final KnotfishMesh mesh=new KnotfishMesh();
    private final WeakHashMap<Knotfish,Bend> bends=new WeakHashMap<>();
    KnotfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    private static final class Bend {
        int last=-1;
        float from,to;
        float sample(Knotfish fish,float partial) {
            if (last!=fish.tickCount) {
                float wrap=fish.wrap()/12f;
                from=last==fish.tickCount-1 && last>=0?to:wrap;
                to=wrap;
                last=fish.tickCount;
            }
            return Mth.lerp(partial,from,to);
        }
    }

    @Override public ResourceLocation getTextureLocation(Knotfish fish) { return SKIN; }
    @Override public void render(Knotfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        boolean live=fish.isAddedToLevel();
        float wrap=live?bends.computeIfAbsent(fish,f->new Bend()).sample(fish,partial):fish.wrap()/12f;
        float tick=(Math.floorMod(fish.tickCount+(live?fish.getId():0),32)+partial)*4;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        if (wrap>=.5f) {
            var rock=live?fish.level().getBlockState(fish.blockPosition().below()):Blocks.STONE.defaultBlockState();
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-18.7f));
            float scale=fish.getScale();
            pose.scale(scale,scale,scale);
            pose.translate(-.03125,0,-.03125);
            pose.scale(.0625f,.116f,.0625f);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(rock,pose,buffers,light,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        renderKnot(fish,wrap,tick,pose,buffers,light);
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }

    void renderKnot(Knotfish fish,float t,PoseStack pose,MultiBufferSource buffers,int light) {
        renderKnot(fish,.81f-.19f*Mth.cos(Mth.TWO_PI*t),128*t,pose,buffers,light);
    }

    void renderKnot(Knotfish fish,float wrap,float tick,PoseStack pose,MultiBufferSource buffers,int light) {
        float scale=fish.getScale();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-18.7f));
        pose.scale(scale,scale,scale);
        pose.translate(0,.06-1.55*.013,0);
        mesh.draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,
                LivingEntityRenderer.getOverlayCoords(fish,0),wrap,tick,1);
        pose.popPose();
    }
}
