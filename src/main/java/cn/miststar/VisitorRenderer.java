package cn.miststar;

import cn.miststar.client.model.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.VertexConsumer;
import cn.miststar.client.model.CelestialDemonGeometry.V;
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
public final class VisitorRenderer extends EntityRenderer<Visitor> {
    private final ResourceLocation skin;
    private final ModelPart root;
    private final ChakaCreatureModel chaka;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        Visitor.TYPES.forEach((id,type)->event.registerEntityRenderer(type.get(),ctx->new VisitorRenderer(ctx,id)));
    }

    private VisitorRenderer(EntityRendererProvider.Context ctx,String id) {
        super(ctx);
        skin=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+id+".png");
        root=switch(id) {
            case "chaka_creature" -> ChakaCreatureModel.createBodyLayer().bakeRoot();
            case "shifting_hound" -> ShiftingHoundParts.createLayer().bakeRoot();
            default -> null;
        };
        chaka=id.equals("chaka_creature")?new ChakaCreatureModel(root):null;
        shadowRadius=switch(id) {
            case "chaka_creature" -> .23f;
            case "celestial_demon" -> .55f;
            default -> .62f;
        };
    }

    @Override public ResourceLocation getTextureLocation(Visitor mob) { return skin; }

    @Override public void render(Visitor mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float speed=Mth.clamp(mob.walkAnimation.speed(partial)*2,0,1);
        float phase=mob.walkAnimation.position(partial);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(skin));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.deathTime>0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90,5*(mob.deathTime+partial))));
        switch(mob.species()) {
            case "hakun_sky_drifter" -> {
                // 哈昆以负 X 为前向，气囊中心位于模型原点
                pose.translate(0,.45,0);
                pose.mulPose(Axis.YP.rotationDegrees(-90));
                var mode=speed>.25f?HakunSkyDrifterGeometry.Pose.CLOUD_TURN:HakunSkyDrifterGeometry.Pose.HOVER;
                HakunSkyDrifterDisplay.draw(pose,out,mode,age/53.,light,overlay);
            }
            case "celestial_demon" -> {
                pose.translate(0,.77,0);
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.scale(.068f,.068f,.068f);
                var matrix=pose.last();
                CelestialDemonGeometry.emit(age/61.,(a,b,c,d,normal,u,v,U,W)->{
                    vertex(out,matrix,a,normal,u,v,light,overlay);
                    vertex(out,matrix,b,normal,U,v,light,overlay);
                    vertex(out,matrix,c,normal,U,W,light,overlay);
                    vertex(out,matrix,d,normal,u,W,light,overlay);
                });
            }
            case "chaka_creature" -> {
                float web=mob.spread(partial);
                chaka.update(age*.14,Math.pow(.5+.5*Math.cos(age*.19),5),1-speed,speed,mob.joints(),web);
                stride(root.getChild("chaka_creature"),phase*1.6f,speed*(1-web),true);
                pose.translate(0,1.5,0);
                pose.scale(1,-1,1);
                root.render(pose,out,light,overlay);
            }
            case "shifting_hound" -> {
                ShiftingHoundParts.present(root,age,mob.isAggressive() || mob.hurtTime>0);
                stride(root,phase*.78f,speed,false);
                pose.translate(0,1.5,0);
                pose.scale(1,-1,1);
                root.render(pose,out,light,overlay);
                HoundVapor.render(mob,root,age,partial,yaw,pose,buffers,light);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private static void vertex(VertexConsumer out,PoseStack.Pose pose,V p,V n,float u,float v,int light,int overlay) {
        out.addVertex(pose.pose(),(float)p.x(),(float)p.y(),(float)p.z()).setColor(-1)
                .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,(float)n.x(),(float)n.y(),(float)n.z());
    }

    // 每帧先恢复各部位的基础姿态，再按对角步态从肩髋到足尖递增行程
    private static void stride(ModelPart body,float phase,float speed,boolean small) {
        if (speed==0) return;
        var fore=small?CHAKA_FRONT:HOUND_FRONT;
        var hind=small?CHAKA_BACK:HOUND_BACK;
        for (int i=0;i<4;i++) {
            String side=small?(i<2?"l_":"r_"):(i<2?"left_":"right_");
            var parts=(i&1)==0?fore:hind;
            float sign=(i==0 || i==3)?1:-1;
            float reach=sign*Mth.cos(phase)*speed*4;
            float lift=Math.max(0,sign*Mth.sin(phase))*speed*2;
            for (String name:parts) {
                var part=body.getChild(side+name);
                float factor=Mth.clamp((small?-part.y:24-part.y)/13,0,1);
                part.z+=reach*(1-.85f*factor);
                part.y-=lift*(1-factor);
            }
        }
    }

    private static final String[] CHAKA_FRONT={"fore_thigh","fore_scale0","fore_scale1","fore_ankle","fore_paw","fore_toe0","fore_toe1"};
    private static final String[] CHAKA_BACK={"hind_thigh","hind_scale0","hind_scale1","hind_ankle","hind_paw","hind_toe0","hind_toe1"};
    private static final String[] HOUND_FRONT={"shoulder","front_crook","front_cannon","front_wrist","front_tip"};
    private static final String[] HOUND_BACK={"haunch","hind_knee","shin","hock","hind_cannon","hind_tip"};
}
