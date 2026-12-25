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

final class OrondeVillagerRenderer extends EntityRenderer<OrondeVillager> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/oronde_villager.png");
    private static final Map<String,Face[]> RIG=load();
    OrondeVillagerRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.71f; }
    @Override public ResourceLocation getTextureLocation(OrondeVillager mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/oronde_villager.json";
        try (var in=new InputStreamReader(OrondeVillagerRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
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
    private static void move(PoseStack p,double x,double y,double z) {
        p.translate(1.72*x,1.72*y,1.72*z);
    }
    @Override public void render(OrondeVillager m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float age=m.tickCount+partial;
        float f=m.lift(partial),h=5.25f*f;
        float wet=m.study()==1 || m.study()<0 && m.isInWaterOrBubble()?1:0;
        float step=m.study()>=0?(1-f)*(float)Math.sin(age*(wet==1?.32:.17)):
                (float)Math.sin(m.walkAnimation.position(partial)*2.9)*Math.min(1,m.walkAnimation.speed(partial)*6);
        if (m.study()<0 && f>0) step=0;
        float unit=m.getScale()/16;
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        draw(p.last(),out,"hull",light,255);
        for (int k=0;k<4;k++) {
            float t=(k==0 || k==3?1:-1)*step;
            float ang=t*(12+14*wet);
            double z=k%2==1?3.25:-3.25;
            double dy=1.75*Math.abs(Math.sin(Math.toRadians(ang)))-4.15*(1-Math.cos(Math.toRadians(ang)))+Math.max(0,t)*.51+wet*.41;
            p.pushPose();
            move(p,0,4.15+dy,z-.17*t);
            p.mulPose(Axis.XP.rotationDegrees(ang));
            move(p,0,-4.15,-z);
            draw(p.last(),out,"foot"+k,light,255);
            p.popPose();
        }
        p.pushPose();
        move(p,0,6,0);
        p.scale(1,(2+f)/3,1);
        move(p,0,-6,0);
        draw(p.last(),out,"socket",light,255);
        p.popPose();
        for (int i=0;i<5;i++) {
            p.pushPose();
            move(p,0,6.5+.25*f,0);
            p.mulPose(Axis.YP.rotationDegrees((i+1)*64*f));
            p.scale(1,.05f+.95f*f,1);
            move(p,0,-6.75,0);
            draw(p.last(),out,"screw"+i,light,255);
            p.popPose();
        }
        p.pushPose();
        move(p,0,6.75+5*f,0);
        p.scale(1,.5f+.5f*f,1);
        move(p,0,-11.75,0);
        draw(p.last(),out,"collar",light,255);
        p.popPose();
        p.pushPose();
        move(p,0,9.73+.21*(1-f)+.28*Math.abs(step),4.75);
        p.mulPose(Axis.XP.rotationDegrees(wet*12));
        move(p,0,-9.73,-4.75);
        draw(p.last(),out,"handle",light,255);
        p.popPose();
        // Both shoulder pairs ride the same upper carriage. Release the spade before folding the elbow.
        move(p,0,h,0);
        draw(p.last(),out,"chest",light,255);
        p.pushPose();
        move(p,0,12.75,0);
        p.mulPose(Axis.YP.rotationDegrees((float)Math.sin(age*.11)*(12-9*f)));
        p.mulPose(Axis.XP.rotationDegrees(f*4));
        move(p,0,-12.75,0);
        draw(p.last(),out,"head",light,255);
        p.popPose();
        for (int sign=-1;sign<=1;sign+=2) {
            p.pushPose();
            move(p,0,7.75,1.12);
            p.mulPose(Axis.XP.rotationDegrees(24*f+5*sign*step));
            move(p,0,-7.75,-1.12);
            draw(p.last(),out,sign<0?"workL":"workR",light,255);
            p.popPose();
        }
        p.pushPose();
        move(p,5.73,9.75+.21*(1-f)+.28*Math.abs(step),.82);
        p.mulPose(Axis.YP.rotationDegrees(-29*(float)Math.sin(f*Math.PI)));
        p.mulPose(Axis.XP.rotationDegrees(75*Math.clamp((f-.39f)/.61f,0f,1f)));
        move(p,-5.73,-9.75,-.82);
        draw(p.last(),out,"toolArm",light,255);
        p.popPose();
        p.pushPose();
        move(p,-5.87,9.75,.85);
        p.mulPose(Axis.YP.rotationDegrees(12+8*f));
        p.mulPose(Axis.XP.rotationDegrees(32*(1-f)+6*step));
        move(p,5.87,-9.75,-.85);
        draw(p.last(),out,"signalArm",light,255);
        if (!m.given()) draw(p.last(),out,"dial",light,255);
        p.popPose();
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
