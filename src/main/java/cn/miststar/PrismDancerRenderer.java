package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static cn.miststar.PrismDancerGeometry.*;

final class PrismDancerRenderer extends EntityRenderer<PrismDancer> {
    private static final ResourceLocation BODY=ResourceLocation.parse(BASE_TEXTURE);
    private static final ResourceLocation WINGS=ResourceLocation.parse(OPTICS_TEXTURE);
    private static final ResourceLocation RIBBON=ResourceLocation.parse("miststar:textures/entity/prism_dancer_tail_refraction_ribbon.png");
    private final ModelPart root=PrismDancerParts.bake();
    PrismDancerRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius=.13f; }
    @Override public ResourceLocation getTextureLocation(PrismDancer e) { return BODY; }
    @Override public void render(PrismDancer e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        float age=e.tickCount+partial,turn=e.mode()==PrismDancer.DISPLAY?1:.68f;
        boolean show=e.mode()!=PrismDancer.CRUISE && e.isAlive();
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        pose.pushPose();
        pose.translate(0,PrismDancer.LIFT*e.getScale(),0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-e.getScale(),-e.getScale(),e.getScale());
        PrismDancerParts.animate(root,age,turn);
        root.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        var eye=pose.last().pose().getRow(2,new org.joml.Vector4f());
        PrismDancerParts.drawOptics(pose,draw.getBuffer(RenderType.entityTranslucent(WINGS)),new Vec(eye.x,eye.y,eye.z),
                age,turn,1,show,light,overlay);
        pose.popPose();
        if (show) ribbon(e,pose.last(),draw.getBuffer(RenderType.entityTranslucent(RIBBON)),light,overlay,partial,turn,yaw);
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
    private record Pair(Vec3 a,Vec3 b,float u,float top,float bottom) {}
    // 实体从最近的尾尖世界坐标取样，投影使用补件中的完整双轨
    private static Pair section(float[] q,boolean live,float angle,float unit,Vec3 origin,float time,float turn) {
        var tail=pose(SECTIONS.getLast(),time,turn);
        Vec[] rail=new Vec[2];
        for (int i=0;i<2;i++) {
            int k=i*5;
            Vec local=new Vec(q[k],q[k+1],q[k+2]);
            if (live) local=new Vec((q[k]-q[5-k])*1.55f,(q[k+1]-q[6-k])*1.55f,8.94f);
            rail[i]=transform(TAIL_END.plus(local),tail,false);
        }
        float u=live?19+(q[3]-1)*108/126:q[3];
        return new Pair(place(rail[0],origin,unit,angle),place(rail[1],origin,unit,angle),u/128,q[4]/96,q[9]/96);
    }
    private static Vec3 place(Vec p,Vec3 origin,float scale,float angle) {
        return origin.add(new Vec3(-p.x(),-p.y(),p.z()).scale(scale).yRot((180-angle)*Mth.DEG_TO_RAD));
    }
    private static void ribbon(PrismDancer e,PoseStack.Pose frame,VertexConsumer out,int light,int overlay,
                               float partial,float turn,float yaw) {
        boolean live=e.isAddedToLevel();
        int count=live?Math.min(60,e.samples()-2):0;
        if (live && count<2) return;
        var current=e.getPosition(partial);
        var type=e.mode()==PrismDancer.ILL?2:live && count<15?0:1;
        var curve=PrismDancerRails.CURVES[type];
        Pair prev=null;
        int steps=live?count:12;
        float[] pair=new float[10];
        for (int j=0;j<=steps;j++) {
            int ago=j*count/steps;
            float angle=yaw;
            Vec3 offset=Vec3.ZERO;
            if (ago>0) {
                var a=e.trace(ago+1);
                var b=e.trace(ago);
                angle=Mth.rotLerp(partial,a.yaw(),b.yaw());
                offset=a.point().lerp(b.point(),partial).subtract(current);
            }
            float u=12f*j/steps;
            int i=Math.min((int)u,11);
            for (int b=0;b<10;b++) pair[b]=Mth.lerp(u-i,curve[i][b],curve[i+1][b]);
            Pair p=section(pair,live,angle,SCALE*e.getScale()/16,offset,e.tickCount+partial-ago,turn);
            if (prev!=null) {
                vertex(frame,out,prev.a,prev.u,prev.top,light,overlay);
                vertex(frame,out,prev.b,prev.u,prev.bottom,light,overlay);
                vertex(frame,out,p.b,p.u,p.bottom,light,overlay);
                vertex(frame,out,p.a,p.u,p.top,light,overlay);
            }
            prev=p;
        }
    }
    private static void vertex(PoseStack.Pose frame,VertexConsumer out,Vec3 p,float u,float v,int light,int overlay) {
        out.addVertex(frame,(float)p.x,(float)p.y,(float)p.z).setColor(-1).setUv(u,v)
                .setOverlay(overlay).setLight(light).setNormal(frame,0,1,0);
    }
}
