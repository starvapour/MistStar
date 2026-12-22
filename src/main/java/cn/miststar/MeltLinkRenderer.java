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

final class MeltLinkRenderer extends EntityRenderer<MeltLink> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/magnet_melt_folk.png");
    private static final Map<String,Face[]> RIG=load();
    private long frame=Long.MIN_VALUE;
    private int nearest=-1;
    MeltLinkRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(MeltLink mob) { return SKIN; }
    @Override public boolean shouldRender(MeltLink mob,Frustum frustum,double x,double y,double z) {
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
        var path="/assets/miststar/assembly/magnet_melt_folk.json";
        try (var in=new InputStreamReader(MeltLinkRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var entry:obj.entrySet()) {
                var faces=g.fromJson(entry.getValue(),float[][].class);
                out.put(entry.getKey(),Arrays.stream(faces).map(Face::create).toArray(Face[]::new));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return Map.copyOf(out);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,String part,int light,int rgba) {
        for (var face:RIG.get(part)) {
            var a=face.data;
            var n=face.normal;
            for (int i=0;i<20;i+=5) out.addVertex(pose,a[i],a[i+1],a[i+2])
                    .setColor(rgba).setUv(a[i+3],a[i+4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    private boolean closest(MeltLink mob) {
        Entity camera=Minecraft.getInstance().getCameraEntity();
        if (camera==null || camera.level()!=mob.level()) return false;
        long now=mob.level().getGameTime();
        if (frame!=now) {
            frame=now;
            nearest=-1;
            double best=64*64;
            int rank=-1;
            for (var e:mob.level().getEntitiesOfClass(MeltLink.class,camera.getBoundingBox().inflate(64))) {
                if (e.isInvisible() || !e.isAlive()) continue;
                double d=e.distanceToSqr(camera);
                int r=e.receiverId()==camera.getId()?2:e.state()>=1 && e.state()<=3?1:0;
                if (d<4096 && (r>rank || r==rank && (d<best || d==best && e.getId()<nearest))) {
                    best=d; rank=r; nearest=e.getId();
                }
            }
        }
        return nearest==mob.getId();
    }
    private void display(PoseStack pose,MultiBufferSource buffers,boolean terminal,int light,int step,int state) {
        for (boolean glass:new boolean[]{false,true}) {
            var out=buffers.getBuffer(glass?RenderType.entityTranslucent(SKIN):RenderType.entityCutoutNoCull(SKIN));
            for (String part:RIG.keySet()) {
                if (MeltShape.terminal(part)!=terminal || MeltShape.translucent(part)!=glass
                        || part.equals("foil") && state==4) continue;
                var q=MeltShape.part(part,step,state);
                int value=LightTexture.pack(Math.max(LightTexture.block(light),q.light()),LightTexture.sky(light));
                pose.pushPose();
                pose.translate(q.x(),q.y(),q.z());
                pose.scale(1,q.height(),1);
                draw(pose.last(),out,part,value,q.rgba());
                pose.popPose();
            }
        }
    }
    @Override public void render(MeltLink e,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        boolean study=e.preview()>=0;
        int state=study?switch(e.preview()) {case 1 -> 3; case 2 -> 2; default -> 0;}:e.state();
        long time=e.level().getGameTime();
        int period=study?70:e.period();
        int step=(int)(Math.floorMod(time-e.epoch(),period)*(long)MeltShape.STEPS/period);
        double theta=Math.atan2(e.getX(),e.getZ());
        if (!study || e.preview()==2) {
            p.pushPose();
            if (!study) {
                p.mulPose(Axis.YP.rotation((float)(theta+Math.PI)));
                float unit=e.getScale()/16;
                p.scale(unit,unit,unit);
            }
            display(p,buffers,true,light,step,state);
            p.popPose();
        }
        if (study && e.preview()!=2 || !study && e.level().dimension()==Cocoon.KEY && closest(e)) {
            p.pushPose();
            if (!study) {
                p.translate(MeltShape.FAR*Math.sin(theta),MeltShape.RISE,MeltShape.FAR*Math.cos(theta));
                p.mulPose(Axis.YP.rotation((float)(theta+Math.PI)));
                float s=(float)MeltShape.SCALE;
                p.scale(s,s,s);
            }
            display(p,buffers,false,light,step,state);
            p.popPose();
        }
        super.render(e,yaw,partial,p,buffers,light);
    }
}
