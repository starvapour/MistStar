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

/** 同一树表记录的两种读法。按观察者的操作重放昼夜反应，数据仅在本图鉴内。 */
final class BarkStudy {
    static final String PAGE="veilrealm_bark_sample";
    private static ResourceLocation id(String suffix) {
        return ResourceLocation.parse("miststar:textures/gui/"+PAGE+"_"+suffix+".png");
    }
    private static final ResourceLocation BARK=id("bark"),UV=id("false_color"),EDGE=id("edge"),CUT=id("cut");
    private boolean night,other;
    private float yaw=17,pitch=9,zoom=1;
    private long touch=-1;

    void reset() {
        night=other=false;
        yaw=17;
        pitch=9;
        zoom=1;
        touch=-1;
    }

    void rotate(double dx,double dy) {
        yaw=Math.clamp(yaw+(float)dx*1.35f,-78f,78f);
        pitch=Math.clamp(pitch+(float)dy,-60f,60f);
    }
    void zoom(double d) {zoom=(float)Math.clamp(zoom*Math.pow(1.15,d),.65,1.8);}

    boolean press(double x,double y) {
        if (x<178 || x>=297 || y<59 || y>=164) return false;
        if (y<74) {
            if (x<237) other=!other;
            else {night=!night;touch=-1;}
        } else touch=Minecraft.getInstance().level.getGameTime();
        return true;
    }

    private record Quad(float[] a,Vector3f normal) {
        static Quad of(float[] v) {
            return new Quad(v,new Vector3f(v[5]-v[0],v[6]-v[1],v[7]-v[2])
                    .cross(v[15]-v[0],v[16]-v[1],v[17]-v[2]).normalize());
        }
    }

    private static final class Mesh {
        static final Quad[][] DATA=load();
        static Quad[][] load() {
            String file="/assets/miststar/assembly/"+PAGE+".json";
            try (var in=new InputStreamReader(BarkStudy.class.getResourceAsStream(file),StandardCharsets.UTF_8)) {
                var groups=new Gson().fromJson(in,float[][][].class);
                Quad[][] out=new Quad[groups.length][];
                for (int i=0;i<groups.length;i++) {
                    out[i]=new Quad[groups[i].length];
                    for (int j=0;j<groups[i].length;j++) out[i][j]=Quad.of(groups[i][j]);
                }
                return out;
            } catch (IOException e) {throw new UncheckedIOException(e);}
        }
    }

    private static void layer(PoseStack.Pose pose,VertexConsumer sink,Quad[] faces,float lift,boolean night) {
        for (var q:faces) {
            var a=q.a;
            var n=q.normal;
            float derivative=(a[1]+a[6]-4)/169;
            float ny=(n.y()+(1.35f*n.x()-.44f*n.z())*lift*derivative)/(1+(night?-.74f:.55f*lift)*derivative);
            float inv=(float)(1/Math.sqrt(n.x()*n.x()+ny*ny+n.z()*n.z()));
            for (int i=0;i<20;i+=5) {
                float r=(a[i+1]-2)/13;
                float curve=lift*r*r;
                // 树表的折线随高度弯起，褶皱的里外层一同变形，不移动根部
                float x=a[i]-7.75f-1.35f*curve;
                float y=a[i+1]-8.5f+(night?-.74f*r*r:.55f*curve);
                float z=a[i+2]-8+.44f*curve;
                sink.addVertex(pose,x,y,z).setColor(255,255,255,255).setUv(a[i+3],a[i+4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880)
                        .setNormal(pose,n.x()*inv,ny*inv,n.z()*inv);
            }
        }
    }

    private static Component title(String name) {
        return Component.translatable("hud.miststar.bark_"+name);
    }

    void draw(GuiGraphics g,int left,int top) {
        var mc=Minecraft.getInstance();
        float t=touch<0?100:mc.level.getGameTime()-touch+mc.getTimer().getGameTimeDeltaPartialTick(false);
        float wave=t>=0 && t<60?(float)Math.sin(t*Math.PI/60):0;
        float lift=night?0:wave*wave;
        g.fill(178,59,297,164,0xff081923);
        g.fill(179,60,236,73,other?0xff554274:0xff24434d);
        g.fill(238,60,296,73,night?0xff323959:0xff24434d);
        g.drawCenteredString(mc.font,title(other?"false":"plain"),207,62,0xffe2eaf0);
        g.drawCenteredString(mc.font,title(night?"night":"day"),267,62,0xffe2eaf0);
        g.enableScissor(left+178,top+74,left+297,top+151);
        var pose=g.pose();
        g.flush();
        com.mojang.blaze3d.platform.Lighting.setupForFlatItems();
        pose.pushPose();
        try {
            pose.translate(238,112,82);
            pose.scale(4.7f*zoom,-4.7f*zoom,4.7f);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            for (int i=0;i<3;i++) {
                var tex=i==0?(other?UV:BARK):i==1?EDGE:CUT;
                var out=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(tex));
                layer(pose.last(),out,Mesh.DATA[i],lift,night);
            }
            g.flush();
        } finally {
            pose.popPose();
            com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
            g.disableScissor();
        }
        g.drawCenteredString(mc.font,title(wave>0?(night?"still":"moved"):"probe"),237,153,0xff9bdac5);
    }
}
