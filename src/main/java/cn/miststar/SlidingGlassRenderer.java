package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class SlidingGlassRenderer implements BlockEntityRenderer<SlidingGlass.Track> {
    private final BlockRenderDispatcher blocks;

    private SlidingGlassRenderer(BlockEntityRendererProvider.Context context) { blocks=context.getBlockRenderDispatcher(); }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SlidingGlass.TYPE.get(),SlidingGlassRenderer::new);
    }
    @Override public AABB getRenderBoundingBox(SlidingGlass.Track track) { return new AABB(track.getBlockPos()).inflate(1); }
    @Override public void render(SlidingGlass.Track track,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var s=track.getBlockState();
        if (s.getValue(SlidingGlass.PARKED)) return;
        var out=SlidingGlass.normal(s);
        var side=SlidingGlass.slide(s);
        float progress=track.travel(partial);
        // 贴墙收纳先移出框厚，再沿轨道侧滑，复位完全反向
        float depth=s.hasProperty(SlidingGlass.DOOR)?13/16f:0;
        if (s.getValue(SlidingGlass.OFFSET)) {
            depth+=Math.min(progress*5,1)*3/16f;
            progress=Mth.clamp((progress-.2f)*1.25f,0,1);
        }
        float offset=progress*progress*(3-2*progress);
        if (s.getValue(SlidingGlass.OPEN)) light=LevelRenderer.getLightColor(track.getLevel(),SlidingGlass.slot(track.getBlockPos(),s));
        pose.pushPose();
        pose.translate(depth*out.getStepX()+offset*side.getStepX(),depth*out.getStepY(),depth*out.getStepZ()+offset*side.getStepZ());
        blocks.getModelRenderer().renderModel(pose.last(),buffers.getBuffer(Sheets.cutoutBlockSheet()),s,
                blocks.getBlockModel(s),1,1,1,light,overlay,ModelData.EMPTY,RenderType.cutout());
        pose.popPose();
    }
}
