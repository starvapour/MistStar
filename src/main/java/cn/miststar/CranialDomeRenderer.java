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

final class CranialDomeRenderer extends EntityRenderer<CranialDome> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/cranial_dome_folk.png");
    private static final float[][] ROOTS=new float[143][];
    private static final Map<String,Face[]> RIG=load();
    CranialDomeRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.71f; }
    @Override public ResourceLocation getTextureLocation(CranialDome mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/cranial_dome_folk.json";
        try (var in=new InputStreamReader(CranialDomeRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            var roots=g.fromJson(obj.get("roots"),float[][].class);
            if (roots.length!=ROOTS.length) throw new IllegalStateException("Filament count");
            System.arraycopy(roots,0,ROOTS,0,ROOTS.length);
            for (var entry:obj.getAsJsonObject("mesh").entrySet()) {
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
    private static final String[] LIMBS={"armL","armR","sleeveL","sleeveR","legL","legR","bootL","bootR"};

    private static void strands(PoseStack p,VertexConsumer out,int light,float time,float z,float tap,boolean veil) {
        for (int i=0;i<ROOTS.length;i++) {
            var r=ROOTS[i];
            double sx=r[0]-.105*r[3],sy=r[1]-.105*r[4],sz=r[2]-.105*r[5];
            double q=time*.132+i*2.3999632;
            double reach=.97+.19*Math.cos(q)+.087*Math.sin(q*1.71);
            double dx=r[3]*reach+.117*Math.sin(q*.74),dy=r[4]*reach+.083*Math.cos(q),dz=r[5]*reach;
            if (r[6]>0) dz+=Math.max(0,10.18-z-sz-dz)*tap;
            float h=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
            p.pushPose();
            p.translate(sx,sy,sz);
            p.mulPose(Axis.YP.rotation((float)Math.atan2(dx,dz)));
            p.mulPose(Axis.XP.rotation((float)-Math.asin(Math.clamp(dy/h,-1,1))));
            if (veil) {
                p.scale(1,1,h);
                draw(p.last(),out,i%3==1?"lilac":"silk",light,255);
            } else {
                p.translate(0,0,h*(.54+.25*Math.sin(q)));
                draw(p.last(),out,i%4==1?"amber":"ice",light,255);
            }
            p.popPose();
        }
    }
    @Override public void render(CranialDome m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        float time=m.tickCount+partial;
        float z=m.offset(partial),y=m.rise(partial),tap=m.tap(partial);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float unit=m.getScale()/16;
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        draw(p.last(),out,"frame",light,255);
        if (!m.sent()) draw(p.last(),out,"plate",light,255);
        p.pushPose();
        p.translate(0,y,z);
        draw(p.last(),out,"dome",light,255);
        draw(p.last(),out,"body",light,255);
        draw(p.last(),out,"garment",light,255);
        for (int i=0;i<LIMBS.length;i++) {
            float pivot=i<4?8.21f:4.22f;
            float angle=(float)Math.sin(.083*time)*(i%2==0?-1:1)*(i<4?7:9)+(i<4?-13:7);
            p.pushPose();
            p.translate(0,pivot,0);
            p.mulPose(Axis.XP.rotationDegrees(angle));
            p.translate(0,-pivot,0);
            draw(p.last(),out,LIMBS[i],light,255);
            p.popPose();
        }
        strands(p,out,light,time,z,tap,false);
        var translucent=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
        strands(p,translucent,light,time,z,tap,true);
        p.popPose();
        draw(p.last(),translucent,"window",light,255);
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
