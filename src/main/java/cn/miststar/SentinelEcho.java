package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** 侍卫副页专用。第二层灰蚀星的局部动作图解，绝不出现在第四层天穹。 */
final class SentinelEcho {
    static final String PAGE="sentinel_echo";
    private static final ResourceLocation METAL=ResourceLocation.parse("miststar:textures/gui/sentinel_echo_metal.png");
    private record Data(float[][][] faces,float[][][] frames) {}
    private record Quad(float u,float[] v,Vector3f normal) {
        static Quad make(float[] v) {
            var normal=new Vector3f(v[4]-v[1],v[5]-v[2],v[6]-v[3])
                    .cross(v[10]-v[1],v[11]-v[2],v[12]-v[3]).normalize();
            return new Quad((v[0]+.5f)/16,v,normal);
        }

        void emit(PoseStack.Pose p,VertexConsumer out) {
            for (int j=1;j<13;j+=3) {
                out.addVertex(p,v[j],v[j+1],v[j+2]).setColor(255,255,255,255).setUv(u,.5f)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880)
                        .setNormal(p,normal.x(),normal.y(),normal.z());
            }
        }
    }
    private record Rig(Quad[][] parts,float[][][] frames) {}
    private static final Rig MODEL=load();

    private static Rig load() {
        String path="/assets/miststar/assembly/sentinel_echo.json";
        try (var reader=new InputStreamReader(SentinelEcho.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
            Data data=new Gson().fromJson(reader,Data.class);
            var parts=new Quad[data.faces.length][];
            for (int i=0;i<parts.length;i++) {
                float[][] faces=data.faces[i];
                parts[i]=new Quad[faces.length];
                for (int j=0;j<faces.length;j++) parts[i][j]=Quad.make(faces[j]);
            }
            return new Rig(parts,data.frames);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static float mix(float[] a,float[] b,int index,float f) {
        return a[index]+(b[index]-a[index])*f;
    }

    static void draw(GuiGraphics g,int left,int top,float zoom,float pitch,float yaw,float age) {
        int count=MODEL.frames.length;
        float frame=(age*2)%count;
        int index=(int)frame;
        float f=frame-index;
        float[][] a=MODEL.frames[index],b=MODEL.frames[(index+1)%count];
        g.fill(178,59,297,164,0xff081923);
        g.hLine(186,288,153,0xff194456);
        g.enableScissor(left+178,top+59,left+297,top+164);
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(237,112,72);
            pose.scale(3.65f*zoom,-3.65f*zoom,3.65f);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(-2.25,-8.2,0);
            var out=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(METAL));
            for (int i=0;i<MODEL.parts.length;i++) {
                float[] p=a[i],q=b[i];
                pose.pushPose();
                pose.translate(mix(p,q,0,f),mix(p,q,1,f),mix(p,q,2,f));
                pose.mulPose(Axis.ZP.rotation(mix(p,q,3,f)));
                for (var face:MODEL.parts[i]) face.emit(pose.last(),out);
                pose.popPose();
            }
            g.flush();
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }
}
