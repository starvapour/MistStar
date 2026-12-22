package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// Ch. 588–589. The observer sees only the afterimage, never a resolved outline of Qiyi.
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class PlumeVision {
    private static ShaderInstance shader;
    private static PhantomPlumeQiyi.Afterimage afterimage;
    private static int viewer;

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent public static void load(RegisterShadersEvent e) throws java.io.IOException {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),Cocoon.id("plume_trance"),
                    DefaultVertexFormat.POSITION),s->shader=s);
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc=Minecraft.getInstance();
        var player=mc.player;
        if (player==null || !player.isAlive() || mc.getCameraEntity()!=player) {
            afterimage=null;
            return;
        }
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        draw((player.tickCount%2400+partial)*.05f,intensity(player,partial));
    }

    static float intensity(Player player,float partial) {
        var effect=player.getEffect(Conditions.trance());
        if (effect==null) {
            afterimage=null;
            return 0;
        }
        if (afterimage==null || viewer!=player.getId()) {
            viewer=player.getId();
            afterimage=new PhantomPlumeQiyi.Afterimage();
        }
        return afterimage.sample(player.tickCount,partial,effect.isInfiniteDuration()?PhantomPlumeQiyi.WINDOW:effect.getDuration());
    }

    static void draw(float time,float intensity) {
        if (shader==null || intensity<=0) return;
        var window=Minecraft.getInstance().getWindow();
        var previous=RenderSystem.getShader();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.setShader(()->shader);
            shader.safeGetUniform("Vision").set((float)window.getWidth()/Math.max(1,window.getHeight()),time,intensity);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.addVertex(-1,-1,0);
            b.addVertex(1,-1,0);
            b.addVertex(1,1,0);
            b.addVertex(-1,1,0);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShader(()->previous);
        }
    }
}
