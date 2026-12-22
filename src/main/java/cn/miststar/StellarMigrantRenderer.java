package cn.miststar;

import cn.miststar.client.model.StellarMigrantAvianGeometry;
import cn.miststar.client.model.StellarMigrantAvianDisplay;
import cn.miststar.client.model.StellarMigrantAvianGeometry.Form;
import cn.miststar.client.model.StellarMigrantAvianGeometry.P;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class StellarMigrantRenderer extends EntityRenderer<StellarMigrant> {
    private record Vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz) {}
    private record Part(int id,Vertex[] vertices) {}
    private record Shape(ResourceLocation atlas,List<Part> parts) {}
    private final Map<Form,Shape> shapes=new EnumMap<>(Form.class);

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StellarMigrant.TYPE.get(),StellarMigrantRenderer::new);
    }

    private StellarMigrantRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        for (var form:Form.values()) shapes.put(form,bake(form));
        shadowRadius=1.28f;
    }

    private static Vector3f delta(P a,P b) {
        var v=a.loc();
        var w=b.loc();
        return new Vector3f((float)(v.x()-w.x()),(float)(v.y()-w.y()),(float)(v.z()-w.z()));
    }

    // 按羽翼和膜缓存面片，避免每帧重复构造左右两套翼片和所有足趾
    private static Shape bake(Form form) {
        var groups=new TreeMap<Integer,List<Vertex>>();
        StellarMigrantAvianGeometry.emit(form,(id,a,b,c,d)->{
            var normal=delta(b,a).cross(delta(c,a));
            if (normal.lengthSquared()<1e-13f) return;
            normal.normalize();
            var part=groups.computeIfAbsent(id,k->new ArrayList<>());
            for (var p:List.of(a,b,c,d)) {
                var v=p.loc();
                part.add(new Vertex((float)v.x(),(float)v.y(),(float)v.z(),(float)p.u(),(float)p.v(),
                        normal.x,normal.y,normal.z));
            }
        });
        var parts=new ArrayList<Part>();
        groups.forEach((key,list)->parts.add(new Part(key,list.toArray(Vertex[]::new))));
        return new Shape(ResourceLocation.parse(StellarMigrantAvianGeometry.texture(form)),parts);
    }

    private static Form form(StellarMigrant mob) {
        return mob.juvenile()?Form.JUVENILE:mob.resting()?Form.ADULT_REST:Form.ADULT;
    }
    @Override public ResourceLocation getTextureLocation(StellarMigrant mob) { return shapes.get(form(mob)).atlas; }

    private static void draw(Part part,PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
        for (var v:part.vertices)
            out.addVertex(pose.pose(),v.x,v.y,v.z).setColor(255,255,255,255).setUv(v.u,v.v)
                    .setOverlay(overlay).setLight(light).setNormal(pose,v.nx,v.ny,v.nz);
    }

    @Override public void render(StellarMigrant mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var shape=shapes.get(form(mob));
        boolean young=mob.juvenile();
        float time=mob.tickCount+partial;
        var motion=new StellarMigrantAvianDisplay(young,time,mob.beat(partial),mob.drive(partial),
                mob.sleepBlend(partial),mob.bank(partial),mob.stride(partial),mob.walking(partial));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float scale=young?.069f:.131f;
        pose.pushPose();
        pose.translate(0,young?.294:2.8,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.deathTime>0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90,5*(mob.deathTime+partial))));
        pose.scale(scale,scale,scale);
        motion.body(pose);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(shape.atlas));
        for (var part:shape.parts) {
            if (part.id==100) out=buffers.getBuffer(RenderType.entityTranslucent(shape.atlas));
            pose.pushPose();
            motion.animate(pose,part.id);
            draw(part,pose.last(),out,light,overlay);
            pose.popPose();
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
