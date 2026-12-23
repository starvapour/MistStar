package cn.miststar;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import static cn.miststar.StarBookRenderer.ramp;

@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
final class BookAurora {
    private static ShaderInstance shader;
    private static final RenderType CURTAIN = RenderType.create("miststar_book_aurora",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 131072,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .createCompositeState(false));

    // 独立缓冲让光幕在手持物和背部装备写完深度后再混合
    @SubscribeEvent public static void buffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(CURTAIN);
    }

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), Cocoon.id("cocoon_sky/book_aurora"),
                DefaultVertexFormat.POSITION_TEX_COLOR), s -> shader = s);
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, float t, boolean firstPerson) {
        if (shader == null) return;
        pose.pushPose();
        pose.translate(0, .58, .49);
        if (!firstPerson) pose.scale(.66f, .66f, .66f);
        float rise = ramp(t, 15, 43) * (1-ramp(t, 73, 87));
        float spread = ramp(t, 20, 51) * (1-ramp(t, 69, 86));
        var out = buffers.getBuffer(CURTAIN);
        // 两重光幕均以书缝为起点，远层托起星空，近层向两侧卷起
        for (int layer=0; layer<2; layer++) {
            for (int i=0; i<52; i++) {
                float u = i/26f-1, next = (i+1)/26f-1;
                for (int j=0; j<8; j++) {
                    vertex(out, pose.last(), u, j/8f, t, rise, spread, layer);
                    vertex(out, pose.last(), next, j/8f, t, rise, spread, layer);
                    vertex(out, pose.last(), next, (j+1)/8f, t, rise, spread, layer);
                    vertex(out, pose.last(), u, (j+1)/8f, t, rise, spread, layer);
                }
            }
        }
        pose.popPose();
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float u, float v,
            float t, float rise, float spread, int layer) {
        float flare = Mth.sin(v * Mth.HALF_PI);
        float x = u*(2 + spread*(layer == 0 ? 29 : 24)*(.28f + .72f*flare));
        float y = v*(1 + 26*rise);
        float bend = Mth.sin(u*8 - t*.092f + v*3);
        float z = flare * rise * ((layer == 0 ? -10 : -6) + u*u*7 + bend*1.3f);
        // 逐本书传入独立的动画时刻，不共享可变的着色器计时
        out.addVertex(pose, x, y, z).setUv(u,v).setColor((int)t, (int)((t-(int)t)*255), layer*255, 255);
    }
}
