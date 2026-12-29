package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RollingFruitRenderer extends EntityRenderer<RollingFruit> {
    private final BlockRenderDispatcher blocks;
    private record Landing(Block block,long tick) {}
    private static final Map<BlockPos,Landing> landings=new HashMap<>();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RollingFruit.TYPE.get(),RollingFruitRenderer::new);
    }

    private RollingFruitRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks=context.getBlockRenderDispatcher();
        shadowRadius=.39f;
    }

    @Override public ResourceLocation getTextureLocation(RollingFruit fruit) { return TextureAtlas.LOCATION_BLOCKS; }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        var level=event.getLevel();
        if (!level.isClientSide() || !(event.getEntity() instanceof RollingFruit entity)
                || !(entity.fruit().getItem() instanceof GiantFruit fruit)) return;
        var pos=entity.restPosition().orElse(null);
        if (pos!=null && level.hasChunkAt(pos) && level.getBlockState(pos).is(fruit.getBlock()))
            landings.put(pos,new Landing(fruit.getBlock(),level.getGameTime()));
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) landings.clear();
    }

    // 区块仍可能显示旧网格。以相机为中心沿视线稍向后画同一模型，屏幕投影不变。
    // 新网格出现的第一帧就会通过深度测试接管，期间只有已放置的方块可以交互。
    @SubscribeEvent public static void renderLandings(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || landings.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if (level==null) return;
        var camera=event.getCamera().getPosition();
        var pose=event.getPoseStack();
        for (var it=landings.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            var pos=entry.getKey();
            var landing=entry.getValue();
            long age=level.getGameTime()-landing.tick;
            if (age<0 || age>=60 || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(landing.block)
                    || age>=10 && mc.levelRenderer.isSectionCompiled(pos) && mc.levelRenderer.hasRenderedAllSections()) {
                it.remove();
                continue;
            }
            pose.pushPose();
            pose.scale(1.0005f,1.0005f,1.0005f);
            pose.translate(pos.getX()-camera.x,pos.getY()-camera.y,pos.getZ()-camera.z);
            mc.getBlockRenderer().renderSingleBlock(landing.block.defaultBlockState(),pose,mc.renderBuffers().bufferSource(),
                    LevelRenderer.getLightColor(level,pos),OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    @Override public void render(RollingFruit entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (!(entity.fruit().getItem() instanceof GiantFruit fruit)) return;
        pose.pushPose();
        pose.translate(0,.5,0);
        pose.mulPose(entity.rotation(partial));
        pose.translate(-.5,-.5,-.5);
        blocks.renderSingleBlock(fruit.getBlock().defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(entity,yaw,partial,pose,buffers,light);
    }
}
