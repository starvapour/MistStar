package cn.miststar;

import cn.miststar.weather.WeatherKind;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import static cn.miststar.WeatherView.strength;
import static cn.miststar.weather.WeatherKind.*;

final class WeatherSky {
    private static final java.util.EnumMap<WeatherKind,ShaderInstance> CLOUDS=new java.util.EnumMap<>(WeatherKind.class);
    private static final WeatherKind[] SKY={RADIATION,CLOUD_RAIN,OCEAN_STORM,THUNDERHEAD,SANDSTORM,BLIZZARD,TORNADO,VORTEX};

    static void register(RegisterShadersEvent event) throws java.io.IOException {
        for (var kind:SKY) {
            var id=ResourceLocation.fromNamespaceAndPath("miststar",kind==VORTEX?"local_weather":"weather_"+kind.key);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),id,DefaultVertexFormat.POSITION),shader->CLOUDS.put(kind,shader));
        }
    }

    private static float cover() {
        float alpha=0;
        for (var kind:SKY) alpha=Math.max(alpha,strength(kind));
        return alpha;
    }

    // 覆盖天空时停画原版平云，弱降雨仍可透过云隙看见近处云层
    static boolean overcast() { return !CLOUDS.isEmpty() && cover()>.46f; }

    static void draw(Matrix4f view,ClientLevel level,float partial,float sun,ResourceLocation noise) {
        float remaining=1;
        int first=SKY.length;
        for (int i=SKY.length-1;i>=0;i--) {
            float opacity=strength(SKY[i]);
            if (opacity<=0) continue;
            first=i;
            remaining*=1-opacity;
            if (remaining<.01f && SKY[i]!=RADIATION) break;
        }
        for (int i=first;i<SKY.length;i++) {
            var shader=CLOUDS.get(SKY[i]);
            if (shader!=null && strength(SKY[i])>0) paint(shader,strength(SKY[i]),view,level,partial,sun,noise);
        }
    }

    private static void paint(ShaderInstance shader,float opacity,Matrix4f view,ClientLevel level,float partial,float sun,ResourceLocation noise) {
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.setShaderTexture(0,noise);
        RenderSystem.setShader(()->shader);
        boolean quiet=Minecraft.getInstance().options.hideLightningFlash().get();
        float flash=quiet?-1:Mth.clamp((level.getSkyFlashTime()-partial)*.5f,0,1);
        shader.safeGetUniform("SkyView").set(view);
        shader.safeGetUniform("Clock").set((level.getGameTime()+partial)*.05f,sun,flash);
        shader.safeGetUniform("Opacity").set(opacity);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,0);
        b.addVertex(1,-1,0);
        b.addVertex(1,1,0);
        b.addVertex(-1,1,0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
