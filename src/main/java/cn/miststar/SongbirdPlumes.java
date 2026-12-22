package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class SongbirdPlumes {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/celestial_songbird_twin_head_coverts.png");
    private static final Map<String,Face[]> RIG=load();

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize().negate();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/celestial_songbird_twin_head_coverts.json";
        try (var in=new InputStreamReader(SongbirdPlumes.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var entry:obj.entrySet()) {
                var faces=g.fromJson(entry.getValue(),float[][].class);
                out.put(entry.getKey(),Arrays.stream(faces).map(Face::create).toArray(Face[]::new));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return Map.copyOf(out);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,String part,int light,int overlay) {
        for (var face:RIG.get(part)) {
            var a=face.data;
            var n=face.normal;
            for (int i=0;i<20;i+=5) out.addVertex(pose,a[i],a[i+1],a[i+2])
                    .setColor(255,255,255,255).setUv(a[i+3],a[i+4])
                    .setOverlay(overlay).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    static void render(ModelPart root,float age,boolean flight,boolean far,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        stack.pushPose();
        root.translateAndRotate(stack);
        var body=root.getChild("body");
        body.translateAndRotate(stack);
        body.getChild("head").translateAndRotate(stack);
        stack.scale(1/16f,1/16f,1/16f);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        plume(stack,out,age,flight,-1,-1.42f,-4.77f,-2.1f,far?"left_far":"left",light,overlay);
        plume(stack,out,age,flight,1,1.44f,-4.73f,-.83f,far?"right_far":"right",light,overlay);
        stack.popPose();
    }

    private static void plume(PoseStack stack,VertexConsumer out,float age,boolean flight,int side,float x,float y,float z,String part,int light,int overlay) {
        stack.pushPose();
        stack.translate(x,y,z);
        stack.mulPose(Axis.YP.rotation(AnimalAccentPose.sweep(side,age,flight)));
        stack.mulPose(Axis.XP.rotation(AnimalAccentPose.pitch(side,age,flight)));
        stack.translate(-x,-y,-z);
        draw(stack.last(),out,part,light,overlay);
        stack.popPose();
    }
}
