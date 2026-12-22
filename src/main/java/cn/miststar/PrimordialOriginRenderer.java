package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class PrimordialOriginRenderer extends EntityRenderer<PrimordialOrigin> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/primordial_origin.png");
    private static final Map<String,Face[]> RIG=load();
    PrimordialOriginRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.43f; }
    @Override public ResourceLocation getTextureLocation(PrimordialOrigin mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize().negate();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/primordial_origin.json";
        try (var in=new InputStreamReader(PrimordialOriginRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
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
                    .setColor(-1).setUv(a[i+3],a[i+4])
                    .setOverlay(overlay).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    static float ramp(float t,float low,float high) {
        float f=Math.clamp((t-low)/(high-low),0,1);
        return f*f*(3-2*f);
    }
    @Override public void render(PrimordialOrigin m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if(m.isInvisible())return;
        int mode=m.mode(),overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        float u=m.elapsed()+partial,cycle=(m.tickCount+partial)*.09f;
        float focus=mode==PrimordialOrigin.EYES?ramp(u,0,28):mode==PrimordialOrigin.LINK?1-ramp(u,0,19):0;
        float fold=mode==PrimordialOrigin.LINK?ramp(u,11,46):mode==PrimordialOrigin.RECORDED?1-ramp(u,0,28):0;
        float cover=mode==PrimordialOrigin.SHY?ramp(u,0,6)-ramp(u,30,56):0;
        float unit=.104f*m.getScale();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        p.scale(1,1+.016f*(float)Math.sin(cycle)-.16f*cover,1);
        for(int i=0;i<10;i++)draw(p.last(),out,"tile"+i,light,overlay);
        for(int i=0;i<2;i++){
            int s=i==0?-1:1;
            if(focus>.015f){
                p.pushPose();
                p.translate(s*1.22,7.81,1.43);
                p.mulPose(Axis.ZP.rotationDegrees(-s*(14+6*(float)Math.sin(cycle+i))));
                p.mulPose(Axis.YP.rotationDegrees(12*(float)Math.sin(cycle+i)));
                p.scale(.48f+.52f*focus,focus,.48f+.52f*focus);
                draw(p.last(),out,"optic"+i,light,overlay);
                p.popPose();
            }
            p.pushPose();
            p.translate(s*1.19,4.71,3.51);
            p.mulPose(Axis.YP.rotationDegrees(s*(12+6*(float)Math.cos(cycle+i))));
            p.mulPose(Axis.XP.rotationDegrees(33+22*cover-27*focus));
            for(int j=0;j<4;j++){
                p.mulPose(Axis.XP.rotationDegrees(-9+5*(float)Math.sin(cycle-j*.64+i)));
                p.mulPose(Axis.YP.rotationDegrees(s*(4-3*focus)));
                draw(p.last(),out,"tip"+j,light,overlay);
                p.translate(0,0,1.01);
            }
            p.popPose();
            if(fold>.015f){
                p.pushPose();
                p.translate(s*2.53,6.75,-.84);
                p.mulPose(Axis.ZP.rotationDegrees(s*(71-62*fold)));
                p.scale(fold,.38f+.62f*fold,.65f+.35f*fold);
                draw(p.last(),out,"flap"+i,light,overlay);
                if(i==1){
                    p.translate(4.36,.03,0);
                    p.scale(.82f,1,1);
                    p.mulPose(Axis.YP.rotationDegrees(90));
                    draw(p.last(),out,"board",light,overlay);
                    if(fold>.98f)draw(p.last(),out,"pads",light,overlay);
                }
                p.popPose();
            }
        }
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
