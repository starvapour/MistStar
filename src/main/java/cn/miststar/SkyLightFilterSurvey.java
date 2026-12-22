package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

// Survey false colour only. Called before the stars, sun, planets, moon masks and local weather.
final class SkyLightFilterSurvey {
    private static final ResourceLocation MAP=ResourceLocation.parse("miststar:textures/environment/sky_light_filter_survey.png");
    static void draw(Matrix4f view,ClientLevel w,Camera camera,float partial,float sun,float clear){
        if(!ScannerView.active() || clear<=0 || !PlanetEcology.nativeWorld(w)
                || !w.hasChunkAt(camera.getBlockPosition()) || !w.canSeeSky(camera.getBlockPosition()))return;
        float solar=SkyLightFilterMesh.solar(sun);
        float a=clear*(.055f+.13f*solar);
        float phase=(Math.floorMod(w.getGameTime(),24000L)+partial)*(float)(Math.PI/12000);
        float x=7*(float)Math.sin(phase),z=5*(float)Math.cos(phase);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0,MAP);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,a);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        b.addVertex(view,x-165,50,z-165).setUv(0,0);
        b.addVertex(view,x+165,50,z-165).setUv(1,0);
        b.addVertex(view,x+165,50,z+165).setUv(1,1);
        b.addVertex(view,x-165,50,z+165).setUv(0,1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderColor(1,1,1,1);
    }
}
