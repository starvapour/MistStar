package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

final class StarGathererRenderer extends EntityRenderer<StarGatherer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/star_gatherer.png");
    // The far field is uniformly scaled 1:64, preserving the 2 km / 4 km viewing angle.
    static final float DISTANCE=4000f/64, MODEL_SCALE=2000f/64/12;
    private static final Map<String,Face[]> RIG=load();
    private long frame=Long.MIN_VALUE;
    private int nearest=-1;
    StarGathererRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(StarGatherer mob) { return SKIN; }
    @Override public boolean shouldRender(StarGatherer mob,Frustum frustum,double x,double y,double z) {
        return mob.shouldRenderAtSqrDistance(mob.distanceToSqr(x,y,z));
    }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/star_gatherer.json";
        try (var in=new InputStreamReader(StarGathererRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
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
    private boolean closest(StarGatherer mob) {
        Entity camera=Minecraft.getInstance().getCameraEntity();
        if (camera==null || camera.level()!=mob.level()) return false;
        long now=mob.level().getGameTime();
        if (frame!=now) {
            frame=now;
            nearest=-1;
            double best=64*64;
            for (var e:mob.level().getEntitiesOfClass(StarGatherer.class,camera.getBoundingBox().inflate(64))) {
                if (e.isInvisible() || !e.isAlive()) continue;
                double d=e.distanceToSqr(camera);
                if (d<best || d==best && e.getId()<nearest) { best=d; nearest=e.getId(); }
            }
        }
        return nearest==mob.getId();
    }
    private static void pivot(PoseStack p,float x,float y,float z,float ax,float ay,float az) {
        p.translate(x,y,z);
        p.mulPose(Axis.ZP.rotationDegrees(az));
        p.mulPose(Axis.YP.rotationDegrees(ay));
        p.mulPose(Axis.XP.rotationDegrees(ax));
        p.translate(-x,-y,-z);
    }
    private static void move(PoseStack p,VertexConsumer out,int light,String name,
                             float x,float y,float z,float ax,float ay,float az) {
        p.pushPose();
        pivot(p,x,y,z,ax,ay,az);
        draw(p.last(),out,name,light,255);
        p.popPose();
    }
    private static void nozzle(PoseStack p,int side,float pulse,float sway,float gift) {
        pivot(p,8+side*3.72f,9.32f,9.08f,-9*gift+2*sway,side*(2+3*gift),side*(2*pulse+4*gift));
    }
    private static void bubble(PoseStack p,MultiBufferSource buffers,int light,float t,boolean gift) {
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(t*.72f));
        if (gift) draw(p.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),"gift",light,255);
        draw(p.last(),buffers.getBuffer(RenderType.entityTranslucent(SKIN)),"bubble",light,gift?255:100);
        p.popPose();
    }
    @Override public void render(StarGatherer m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        float time=m.tickCount+partial;
        boolean study=m.study()>=0;
        if (!study) {
            p.pushPose();
            p.translate(0,m.getBbHeight()*.5f,0);
            float s=m.getScale()*.92f;
            p.scale(s,s,s);
            bubble(p,buffers,light,time,!m.sent());
            p.popPose();
        }
        if (study || closest(m)) {
            float scan=m.focus(partial), gift=m.wave(partial);
            float pulse=(float)Math.sin(time*.068f), sway=(float)Math.sin(time*.035f);
            p.pushPose();
            if (!study) {
                double theta=Math.atan2(m.getX(),m.getZ());
                p.translate(DISTANCE*Math.sin(theta),3+sway*.28,DISTANCE*Math.cos(theta));
                p.mulPose(Axis.YP.rotation((float)(theta+Math.PI)));
                p.scale(MODEL_SCALE,MODEL_SCALE,MODEL_SCALE);
            } else {
                // 图鉴需要容纳完整触肢跨度，绕既有观察中心变换
                p.translate(0,6,0);
                p.scale(.64f,.64f,.64f);
                p.translate(0,-6,0);
            }
            p.translate(-8,-1.5f,-8);
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
            draw(p.last(),out,"body",light,255);
            for (int side=-1;side<=1;side+=2) {
                String end=side<0?"L":"R";
                p.pushPose();
                pivot(p,8+side*3.6f,11.05f,6.36f,5*scan+1.5f*sway,side*4*scan,side*(1.7f*pulse-2.6f*scan));
                draw(p.last(),out,"sense"+end,light,255);
                move(p,out,light,"fan"+end,8+side*7.12f,12.13f,6.95f,-8+9*scan,-side*(12+14*scan),0);
                p.popPose();
                p.pushPose();
                nozzle(p,side,pulse,sway,gift);
                draw(p.last(),out,"paint"+end,light,255);
                p.popPose();
                move(p,out,light,"walk"+end,8+side*3.54f,7.32f,7.29f,side*4*sway,0,side*.62f*pulse);
                move(p,out,light,"feed"+end,8+side*1.76f,5.4f,9.1f,1.8f*pulse,0,-side*2*scan);
            }
            int core=LightTexture.pack(Math.max(LightTexture.block(light),Math.round(12+pulse*1.25f+1.5f*gift)),LightTexture.sky(light));
            draw(p.last(),out,"core",core,255);
            draw(p.last(),buffers.getBuffer(RenderType.entityTranslucent(SKIN)),"skin",light,255);
            if (gift>.01f) {
                p.pushPose();
                // 送泡从右绘肢孔口起步，与绘肢共用关节
                nozzle(p,1,pulse,sway,gift);
                p.translate(12.8,5.5+gift*(1.17+.4*pulse),13.61+1.27*gift);
                p.scale(gift*2,gift*2,gift*2);
                bubble(p,buffers,light,time,true);
                p.popPose();
            }
            p.popPose();
        }
        super.render(m,yaw,partial,p,buffers,light);
    }
}
