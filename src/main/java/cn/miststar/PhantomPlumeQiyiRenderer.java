package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import static cn.miststar.PhantomPlumeQiyiGeometry.*;

final class PhantomPlumeQiyiRenderer extends EntityRenderer<PhantomPlumeQiyi> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/phantom_plume_qiyi.png");
    private static final ResourceLocation RIPPLE=ResourceLocation.parse("miststar:textures/entity/phantom_plume_qiyi_ripple.png");
    private record Sample(float[] xyz,float[] normals) {}
    // 两个常态各只缓存一个完整周期。过渡姿态使用临时帧，所有帧共享拓扑。
    private final Sample[][] cycle=new Sample[2][64];
    private final Quad[] faces=frame(0,0).quads().toArray(Quad[]::new);
    PhantomPlumeQiyiRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius=.37f; }
    @Override public ResourceLocation getTextureLocation(PhantomPlumeQiyi mob) { return BODY; }
    private Sample sample(int time,int lift) {
        int side=lift==0?0:1;
        boolean steady=lift==0 || lift==8;
        if (steady && cycle[side][time]!=null) return cycle[side][time];
        var v=frame(time/64.,lift/8.).vertices();
        float[] xyz=new float[3*v.size()],normals=new float[3*faces.length];
        int i=0;
        for (var p:v) {
            xyz[i++]=(float)p.x()*UNIT;
            xyz[i++]=(float)p.y()*UNIT;
            xyz[i++]=(float)p.z()*UNIT;
        }
        i=0;
        for (var q:faces) {
            var n=v.get(q.c()).minus(v.get(q.a())).cross(v.get(q.d()).minus(v.get(q.b()))).unit();
            normals[i++]=(float)n.x();
            normals[i++]=(float)n.y();
            normals[i++]=(float)n.z();
        }
        var result=new Sample(xyz,normals);
        if (steady) cycle[side][time]=result;
        return result;
    }
    private void feathers(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,Sample s) {
        int i=0;
        for (var q:faces) {
            for (int j=0;j<4;j++) {
                int p=q.vertex(j)*3;
                out.addVertex(pose,s.xyz[p],s.xyz[p+1],s.xyz[p+2]).setColor(-1).setUv(q.texU(j),q.texV(j))
                        .setOverlay(overlay).setLight(light).setNormal(pose,s.normals[i],s.normals[i+1],s.normals[i+2]);
            }
            i+=3;
        }
    }
    @Override public void render(PhantomPlumeQiyi e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        float age=e.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        pose.pushPose();
        pose.scale(e.getScale(),e.getScale(),e.getScale());
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        feathers(pose.last(),draw.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay,sample(e.tickCount&63,e.lift()));
        pose.popPose();
        float alpha=e.isAddedToLevel() && entityRenderDispatcher.camera.getEntity() instanceof Player p
                && p.hasEffect(Conditions.trance()) && e.visibleTo(p)?PlumeVision.intensity(p,partial):0;
        if (alpha>0 || e.studyRipple()) {
            pose.translate(0,.85f+e.lift()*.045f,0);
            if (alpha>0) pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(Axis.ZP.rotation(age*.009f));
            float r=1.66f+.065f*(float)Math.sin(age*.036f);
            var out=draw.getBuffer(RenderType.entityTranslucent(RIPPLE));
            int color=e.studyRipple()?-1:Math.round(255*alpha)<<24 | 0xffffff;
            ripple(pose.last(),out,-r,r,0,0,light,overlay,color);
            ripple(pose.last(),out,-r,-r,0,1,light,overlay,color);
            ripple(pose.last(),out,r,-r,1,1,light,overlay,color);
            ripple(pose.last(),out,r,r,1,0,light,overlay,color);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
    private static void ripple(PoseStack.Pose pose,VertexConsumer out,float x,float y,float u,float v,int light,int overlay,int color) {
        out.addVertex(pose,x,y,0).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,0,0,1);
    }
}
