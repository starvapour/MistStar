package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class TianyuanRecordRenderer extends EntityRenderer<TianyuanRecord> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/ancient_tianyuan_crystal_folk.png");
    private static final Map<String,Face[]> RIG=load();
    TianyuanRecordRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(TianyuanRecord mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/ancient_tianyuan_crystal_folk.json";
        try (var in=new InputStreamReader(TianyuanRecordRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var entry:obj.entrySet()) {
                var faces=g.fromJson(entry.getValue(),float[][].class);
                out.put(entry.getKey(),Arrays.stream(faces).map(Face::create).toArray(Face[]::new));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return Map.copyOf(out);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,String part,int light,int alpha) {
        for (var face:RIG.get(part)) {
            var a=face.data;
            var n=face.normal;
            for (int i=0;i<20;i+=5) out.addVertex(pose,a[i],a[i+1],a[i+2])
                    .setColor(255,255,255,alpha).setUv(a[i+3],a[i+4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    static float ramp(float t,float low,float high) {
        float f=Math.clamp((t-low)/(high-low),0,1);
        return f*f*(3-2*f);
    }
    @Override public void render(TianyuanRecord m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        float time=m.phase(partial);
        float fold=ramp(time,66,86)-ramp(time,150,172);
        float plug=ramp(time,172,194)-ramp(time,216,240);
        float cycle=(float)(time*Math.PI/120);
        float unit=m.getScale()/16;
        int signal=LightTexture.pack(Math.max(8,LightTexture.block(light)),LightTexture.sky(light));
        int glint=LightTexture.pack(Math.max(11,LightTexture.block(light)),LightTexture.sky(light));
        var out=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        draw(p.last(),out,"frame",signal,182);
        p.translate(.44*Math.sin(cycle),.89*Math.sin(2*cycle),.37*Math.cos(cycle));
        p.mulPose(Axis.YP.rotationDegrees((float)(8*Math.sin(cycle))));
        draw(p.last(),out,"crystal",light,229);
        draw(p.last(),out,"sensor",signal,240);
        p.pushPose();
        p.scale(1-.225f*fold,1,1-.225f*fold);
        draw(p.last(),out,"rings",light,225);
        float spark=(float)Math.max(0,Math.sin(cycle*7)-.70);
        if (spark>.01f) draw(p.last(),out,"flash",glint,(int)(spark*650));
        p.popPose();
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(30));
        p.translate(0,19.05,11.35-2.55*fold);
        draw(p.last(),out,"module",plug>.8?glint:signal,240);
        p.popPose();
        for (int i=0;i<6;i++) {
            float sweep=(float)Math.sin(cycle*3+i*1.1);
            float plugArm=i==0?plug:0;
            float angle=(40+6*sweep)*(1-fold)+11*fold;
            float upper=angle*(1-plugArm)*(1-plugArm)+93*plugArm*plugArm*plugArm;
            float lower=(float)(7+6*Math.cos(cycle*2+i*.87))*(1-fold);
            lower+=(154-lower)*plugArm;
            p.pushPose();
            p.mulPose(Axis.YP.rotationDegrees(30+60*i));
            p.translate(0,14.38,3.78);
            p.mulPose(Axis.XP.rotationDegrees(-upper));
            draw(p.last(),out,"upper",light,240);
            p.translate(0,-5.25,0);
            p.mulPose(Axis.XP.rotationDegrees(upper-lower));
            draw(p.last(),out,"lower",light,244);
            p.translate(0,-4.65,0);
            p.mulPose(Axis.ZP.rotationDegrees((1-plugArm)*12*sweep));
            p.mulPose(Axis.XP.rotationDegrees(-22*plugArm));
            draw(p.last(),out,"fringe",i==0 && plug>.8?glint:signal,246);
            p.popPose();
        }
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
