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

final class InkshadeRenderer extends EntityRenderer<Inkshade> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/inkshade.png");
    private static final Map<String,Face[]> RIG=load();
    InkshadeRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.46f; }
    @Override public ResourceLocation getTextureLocation(Inkshade mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/inkshade.json";
        try (var in=new InputStreamReader(InkshadeRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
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
    @Override public void render(Inkshade m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float age=m.tickCount+partial;
        float reach=m.reach(partial),offer=m.offer(partial);
        float roll=(float)Math.sin(age*.38)*reach*(1-offer);
        float step=(float)Math.sin(m.walkAnimation.position(partial)*3)*Math.min(1,m.walkAnimation.speed(partial)*7);
        if (m.study()>=0) step=.7f*(1-reach)*(float)Math.sin(age*.16);
        float unit=m.getScale()/16;
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        draw(p.last(),out,"body",light,255);
        p.pushPose();
        p.translate(0,22,0);
        p.mulPose(Axis.YP.rotationDegrees((1-reach)*13*(float)Math.sin(age*.052)));
        p.mulPose(Axis.XP.rotationDegrees(-4+reach*10-offer*6));
        p.translate(0,-22,0);
        draw(p.last(),out,"head",light,255);
        p.popPose();
        for (int sign=-1;sign<=1;sign+=2) {
            String side=sign<0?"L":"R";
            p.pushPose();
            p.translate(0,11.2f+Math.abs(step)*.31f+Math.max(0,sign*step)*.72f,sign*step*.9f);
            p.mulPose(Axis.XP.rotationDegrees(-sign*step*5));
            p.translate(0,-11.2f,0);
            draw(p.last(),out,"leg"+side,light,255);
            p.popPose();
            p.pushPose();
            p.translate(sign*5.38f,15,.88f);
            p.mulPose(Axis.YP.rotationDegrees(-sign*(7+36*reach-5*offer)));
            p.mulPose(Axis.XP.rotationDegrees(73-68*reach+4*offer+sign*4*roll+4*step*sign*(1-reach)));
            p.mulPose(Axis.ZP.rotationDegrees(sign*(14*reach+10*roll)));
            draw(p.last(),out,"arm"+side,light,255);
            if (reach>.85f && m.state()!=Inkshade.SENT) draw(p.last(),out,"pore"+side,light,255);
            p.popPose();
        }
        if (reach>.7f && m.state()!=Inkshade.SENT) {
            float f=(reach-.7f)/.3f*(.81f+.19f*offer);
            p.pushPose();
            double angle=Math.toRadians(73-68*reach+4*offer);
            double height=15+.84*Math.cos(angle)-5.8*Math.sin(angle)+1.18*f;
            p.translate(.24f*roll,height,5.54f+.63f*offer);
            p.mulPose(Axis.YP.rotationDegrees(roll*42));
            p.scale(f,f,f);
            draw(p.last(),out,"bead",light,255);
            p.popPose();
        }
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
