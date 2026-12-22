package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class SkyConeSnailRenderer extends EntityRenderer<SkyConeSnail> {
    private static final ResourceLocation WET=ResourceLocation.parse("miststar:textures/entity/sky_cone_snail_support.png");
    private static void vessel(com.mojang.blaze3d.vertex.VertexConsumer out,PoseStack.Pose p,SkyRecovery.Point q,
                               SkyRecovery.Point n,int light,int overlay) {
        out.addVertex(p,(float)q.x()/16,(float)q.y()/16,(float)q.z()/16).setColor(255,52,60,255)
                .setUv(226.5f/256,165.5f/256).setOverlay(overlay).setLight(light)
                .setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    private void flush(PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var body=shell.getChild("root");
        var cone=body.getChild("cone");
        pose.pushPose();
        shell.translateAndRotate(pose);
        body.translateAndRotate(pose);
        cone.translateAndRotate(pose);
        for(int i=0;i<eyes.length;i++) {
            pose.pushPose();
            cone.getChild("facet_"+i/8+"_"+i%8).translateAndRotate(pose);
            eyes[i].translateAndRotate(pose);
            var p=pose.last();
            SkyRecovery.capillaries((tile,a,b,c,d)->{
                var n=b.sub(a).cross(d.sub(a)).unit();
                vessel(out,p,a,n,light,overlay);
                vessel(out,p,b,n,light,overlay);
                vessel(out,p,c,n,light,overlay);
                vessel(out,p,d,n,light,overlay);
            });
            pose.popPose();
        }
        pose.popPose();
    }
    private static void limb(com.mojang.blaze3d.vertex.VertexConsumer out,PoseStack.Pose p,SkyRecovery.Point q,
                             SkyRecovery.Point n,float u,float v,int light,int overlay) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z()).setColor(-1).setUv(u,v)
                .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    private static void brace(PoseStack.Pose pose,MultiBufferSource buffers,float t,int light,int overlay) {
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(WET));
        SkyRecovery.arms(t,(tile,a,b,c,d)->{
            var n=b.sub(a).cross(d.sub(a)).unit();
            float u=.5f*tile;
            limb(out,pose,a,n,u+.01f,.01f,light,overlay);
            limb(out,pose,b,n,u+.49f,.01f,light,overlay);
            limb(out,pose,c,n,u+.49f,.99f,light,overlay);
            limb(out,pose,d,n,u+.01f,.99f,light,overlay);
        });
    }

    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+SkyConeSnail.ID+".png");
    private final ModelPart shell=SkyConeSnailParts.bakeOpaque(),glass=SkyConeSnailParts.bakeCrystal();
    private final ModelPart[] bands=new ModelPart[28],eyes=new ModelPart[24];

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(SkyConeSnail.TYPE.get(),SkyConeSnailRenderer::new);
    }

    private SkyConeSnailRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.45f;
        var body=shell.getChild("root");
        for (int i=0;i<bands.length;i++) bands[i]=body.getChild("sac").getChild("band_"+i);
        for (int i=0;i<eyes.length;i++) {
            var key=i/8+"_"+i%8;
            eyes[i]=body.getChild("cone").getChild("facet_"+key).getChild("ocular_"+key);
        }
    }

    @Override public ResourceLocation getTextureLocation(SkyConeSnail mob) { return SKIN; }

    private static void extend(ModelPart layer,float age,float reach,float pressure,float drift) {
        SkyConeSnailParts.animate(layer,age,pressure,drift);
        var root=layer.getChild("root");
        var cone=root.getChild("cone");
        cone.y=pressure>0?cone.y:SkyRecovery.inset(reach);
        cone.yScale=SkyRecovery.reach(reach);
        for(int i=0;i<8;i++) {
            var window=cone.getChild("facet_2_"+i);
            window.y+=12.0f*SkyRecovery.lookout(reach);
            window.xRot+=1.37f*SkyRecovery.lookout(reach);
        }
        root.getChild("drape").yScale=.14f+.14f*reach;
    }

    @Override public void render(SkyConeSnail mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        boolean lodged=mob.grounded();
        float t=mob.recovery()+partial;
        float reach=lodged?1:mob.study()==1?0:mob.isAddedToLevel()?mob.extension(partial):1;
        float pressure=mob.diving()?1:0;
        float drift=mob.diving() || lodged?0:1;
        extend(shell,age,reach,pressure,drift);
        extend(glass,age,reach,pressure,drift);

        float breath=mob.warning()?1+.24f*reach:1+.026f*drift*Mth.sin(age*.12f);
        for (int i=0;i<bands.length;i++) {
            float radius=mob.diving()?Mth.clamp(.79f+.034f*(i-14),.36f,1.12f):breath;
            bands[i].xScale=bands[i].zScale=radius;
        }
        var body=shell.getChild("root");
        float fill=SkyRecovery.inflation(t);
        if(lodged) {
            var bag=body.getChild("sac");
            bag.y=9.1f*(1-fill);
            bag.yScale=.18f+.82f*fill;
            bag.xScale=bag.zScale=.81f+.19f*fill;
            body.getChild("drape").yScale=.28f+.57f*(1-fill);
        }
        var person=lodged?mob.level().getEntity(mob.stare()):null;
        float aim=person==null?0:(float)Math.atan2(person.getX()-mob.getX(),person.getZ()-mob.getZ())+(float)Math.toRadians(yaw);
        for (int i=0;i<eyes.length;i++) {
            float loose=lodged?1:1-reach;
            eyes[i].x=person==null?.18f*loose*Mth.sin(age*.09f+i):.26f*Mth.sin(i*.785398f-aim);
            eyes[i].y+=person==null?.12f*loose*Mth.cos(age*.11f+3*i):-.14f;
        }

        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        if(lodged) {
            brace(pose.last(),buffers,t,light,overlay);
            float a=SkyRecovery.angle(t);
            pose.translate(-1.1184f*Mth.sin(a),SkyRecovery.seat(t),0);
            pose.mulPose(Axis.ZP.rotation(a));
        } else {
            pose.translate(0,.825f,0);
            if (mob.diving()) pose.mulPose(Axis.XP.rotationDegrees(90-mob.getViewXRot(partial)));
            pose.translate(0,.38f*reach,0);
        }
        pose.scale(1,-1,1);
        shell.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        if(person!=null)flush(pose,buffers,light,overlay);
        glass.render(pose,buffers.getBuffer(SkyConeSnailParts.crystalType(SKIN)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
