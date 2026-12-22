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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class XiRelics {
    static final String PAGE="xi_relics";
    private static final ResourceLocation HELM=id(""), CLOTH=id("_cloth"), PALETTE=id("_weave");
    private static ResourceLocation id(String part) {return Cocoon.id("textures/gui/"+PAGE+part+".png");}
    private int choice;
    private boolean detail;
    private float yaw,pitch,zoom=1;
    private record Face(float[] points,Vector3f normal,float bias) {
        static Face of(float[] a) {
            var n=new Vector3f(a[3]-a[0],a[4]-a[1],a[5]-a[2])
                    .cross(a[9]-a[0],a[10]-a[1],a[11]-a[2]).normalize();
            float x=(a[0]+a[6])*.5f, y=(a[1]+a[7])*.5f;
            float bias=.75f*(float)Math.sin(x*1.27-y*.3)+.32f*(a[2]+a[8]);
            return new Face(a,n,bias);
        }
    }
    private static final class Mesh {
        static final Face[][] DATA=load();
        private static Face[][] load() {
            try (var in=new InputStreamReader(XiRelics.class.getResourceAsStream("/assets/miststar/assembly/"+PAGE+".json"),StandardCharsets.UTF_8)) {
                var source=new Gson().fromJson(in,float[][][].class);
                var out=new Face[source.length][];
                for (int i=0;i<source.length;i++) {
                    out[i]=new Face[source[i].length];
                    for (int j=0;j<source[i].length;j++) out[i][j]=Face.of(source[i][j]);
                }
                return out;
            } catch (IOException e) {throw new UncheckedIOException(e);}
        }
    }

    void reset() {
        choice=0;
        zoom=1;
        orient(false);
    }
    private void orient(boolean study) {
        detail=study;
        yaw=study?(choice==0?8:-24):(choice==0?8:-13);
        pitch=study?(choice==0?-65:-36):(choice==0?5:8);
    }
    void rotate(double dx,double dy) {
        yaw=(yaw+(float)dx*1.6f)%360;
        pitch=Math.clamp(pitch-(float)dy,-83,83);
    }
    void zoom(double d) {zoom=(float)Math.clamp(zoom*Math.pow(1.15,d),.7,1.85);}

    boolean press(double x,double y) {
        if (x<178 || x>=297 || y<59 || y>=164) return false;
        if (y<78) {
            choice=x<237?0:1;
            orient(false);
        } else if (y>=150) orient(!detail);
        return true;
    }
    private static Component label(String key) {return Component.translatable("hud.miststar.xi_"+key);}
    Component text() {return label(choice==0?"helmet_note":"cloth_note");}
    private void tab(GuiGraphics g,int x,int index,ResourceLocation icon,String name) {
        g.fill(x,60,x+58,77,choice==index?0xff41615d:0xff203647);
        g.blit(icon,x+2,60,0,0,16,16,16,16);
        g.drawCenteredString(Minecraft.getInstance().font,label(name),x+37,64,0xffeef4fa);
    }

    void draw(GuiGraphics g,int left,int top) {
        g.fill(178,59,297,164,0xff142634);
        tab(g,179,0,HELM,"helm");
        tab(g,238,1,CLOTH,"cloth");
        g.enableScissor(left+178,top+78,left+297,top+150);
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(237.5,114,82);
            float scale=4.35f*zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            var sink=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(PALETTE));
            var transform=pose.last();
            float angle=(float)Math.toRadians(yaw),dy=(float)Math.sin(Math.toRadians(pitch));
            float sx=(float)Math.sin(angle),cz=(float)Math.cos(angle);
            for (var face:Mesh.DATA[choice]) {
                var a=face.points;
                var n=face.normal;
                float tone=a[12];
                // 反光依赖转角、褶面坡度与观察方向，内壁不绘制亮纹
                if (choice==1) {
                    float glint=1-Math.abs(face.bias+sx*1.6f+dy*.75f);
                    if (glint>0 && n.z()*cz-n.x()*sx>.15f)
                        tone=Math.min(7,tone+Math.round(glint*glint*2));
                }
                float u=(tone+choice*8+.5f)/16;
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
        g.fill(179,150,296,163,0xff224051);
        g.drawCenteredString(Minecraft.getInstance().font,label(detail?"reset":choice==0?"inside":"glint"),237,153,0xffbdede6);
    }
}
