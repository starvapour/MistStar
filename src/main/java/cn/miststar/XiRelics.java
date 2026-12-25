package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class XiRelics {
    static final String PAGE="xi_relics";
    private static final ResourceLocation PALETTE=Cocoon.id("textures/gui/"+PAGE+"_weave.png");
    private float yaw=8,pitch=5,zoom=1;
    private boolean manual;
    private record Face(float[] points,Vector3f normal) {
        static Face of(float[] a) {
            var n=new Vector3f(a[3]-a[0],a[4]-a[1],a[5]-a[2])
                    .cross(a[9]-a[0],a[10]-a[1],a[11]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static final class Mesh {
        static final Face[] HELMET=load();
        private static Face[] load() {
            try (var in=new InputStreamReader(XiRelics.class.getResourceAsStream("/assets/miststar/assembly/"+PAGE+".json"),StandardCharsets.UTF_8)) {
                var source=new Gson().fromJson(in,float[][][].class);
                var out=new Face[source[0].length];
                for (int j=0;j<source[0].length;j++) out[j]=Face.of(source[0][j]);
                return out;
            } catch (IOException e) {throw new UncheckedIOException(e);}
        }
    }

    void reset() {
        yaw=8;
        pitch=5;
        zoom=1;
        manual=false;
    }

    void rotate(double dx,double dy) {
        manual=true;
        yaw=(yaw+(float)dx*1.6f)%360;
        pitch=Math.clamp(pitch-(float)dy,-83,83);
    }

    void zoom(double d) {zoom=(float)Math.clamp(zoom*Math.pow(1.15,d),.7,1.85);}

    void draw(GuiGraphics g,int left,int top) {
        var mc=Minecraft.getInstance();
        float time=mc.level.getGameTime()%3600+mc.getTimer().getGameTimeDeltaPartialTick(false);
        float angle=manual ? yaw : yaw+time*.4f;
        g.fill(178,59,297,167,0xff142634);
        g.enableScissor(left+178,top+59,left+297,top+167);
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(237.5,113,82);
            float scale=5.1f*zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            var sink=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(PALETTE));
            var transform=pose.last();
            for (var face:Mesh.HELMET) {
                var a=face.points;
                var n=face.normal;
                float u=(a[12]+.5f)/16;
                for (int i=0;i<12;i+=3)
                    sink.addVertex(transform,a[i],a[i+1],a[i+2]).setColor(-1).setUv(u,.5f)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880)
                            .setNormal(transform,n.x(),n.y(),n.z());
            }
            g.flush();
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }
}
