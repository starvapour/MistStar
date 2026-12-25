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

/** 彼界树皮动态标本，循环重放白昼褶皱舒展反应 */
final class BarkStudy {
    static final String PAGE="veilrealm_bark_sample";
    private static ResourceLocation id(String suffix) {
        return ResourceLocation.parse("miststar:textures/gui/"+PAGE+"_"+suffix+".png");
    }
    private static final ResourceLocation BARK=id("bark"),EDGE=id("edge"),CUT=id("cut");
    private float yaw=17,pitch=9,zoom=1;

    void reset() {
        yaw=17;
        pitch=9;
        zoom=1;
    }

    void rotate(double dx,double dy) {
        yaw=Math.clamp(yaw+(float)dx*1.35f,-78f,78f);
        pitch=Math.clamp(pitch+(float)dy,-60f,60f);
    }

    void zoom(double d) {zoom=(float)Math.clamp(zoom*Math.pow(1.15,d),.65,1.8);}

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

    private static void layer(PoseStack.Pose pose,VertexConsumer sink,Quad[] faces,float lift) {
        for (var q:faces) {
            var a=q.a;
            var n=q.normal;
            float derivative=(a[1]+a[6]-4)/169;
            float ny=(n.y()+(1.35f*n.x()-.44f*n.z())*lift*derivative)/(1+.55f*lift*derivative);
            float inv=(float)(1/Math.sqrt(n.x()*n.x()+ny*ny+n.z()*n.z()));
            for (int i=0;i<20;i+=5) {
                float r=(a[i+1]-2)/13;
                float curve=lift*r*r;
                // 树表的折线随高度弯起，褶皱的里外层一同变形，不移动根部
                float x=a[i]-7.75f-1.35f*curve;
                float y=a[i+1]-8.5f+.55f*curve;
                float z=a[i+2]-8+.44f*curve;
                sink.addVertex(pose,x,y,z).setColor(255,255,255,255).setUv(a[i+3],a[i+4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880)
                        .setNormal(pose,n.x()*inv,ny*inv,n.z()*inv);
            }
        }
    }

    void draw(GuiGraphics g,int left,int top) {
        var mc=Minecraft.getInstance();
        float t=(mc.level.getGameTime()%120)+mc.getTimer().getGameTimeDeltaPartialTick(false);
        float wave=t<60 ? (float)Math.sin(t*Math.PI/60) : 0;
        float lift=wave*wave;
        g.fill(178,59,297,167,0xff081923);
        g.enableScissor(left+178,top+59,left+297,top+167);
        var pose=g.pose();
        g.flush();
        com.mojang.blaze3d.platform.Lighting.setupForFlatItems();
        pose.pushPose();
        try {
            pose.translate(238,113,82);
            pose.scale(5.2f*zoom,-5.2f*zoom,5.2f);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            for (int i=0;i<3;i++) {
                var tex=i==0?BARK:i==1?EDGE:CUT;
                var out=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(tex));
                layer(pose.last(),out,Mesh.DATA[i],lift);
            }
            g.flush();
        } finally {
            pose.popPose();
            com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
            g.disableScissor();
        }
    }
}
