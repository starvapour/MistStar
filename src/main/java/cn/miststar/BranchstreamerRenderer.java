package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.BranchstreamerGeometry.*;

final class BranchstreamerRenderer extends EntityRenderer<Branchstreamer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/branchstreamer.png");
    private static final float[] UV=new float[mesh(0,1).size()*8];
    private static final float[][] DRY=frames(1);
    private static final float[][] RAIN=frames(1.45f);

    // 附枝、风雨与滑翔共用同一图集，关节在相邻刻之间插值
    private static float[][] frames(float wind) {
        float[][] frames=new float[PERIOD][];
        for (int i=0;i<PERIOD;i++) {
            float[] data=frames[i]=new float[UV.length/8*15];
            int j=0,k=0;
            for (var face:mesh(i,wind)) {
                var a=face.a().p();
                var n=face.b().p().minus(a).cross(face.c().p().minus(a)).normal();
                data[j++]=(float)n.x();
                data[j++]=(float)n.y();
                data[j++]=(float)n.z();
                for (var point:new Point[]{face.a(),face.b(),face.c(),face.d()}) {
                    data[j++]=(float)point.p().x();
                    data[j++]=(float)point.p().y();
                    data[j++]=(float)point.p().z();
                    if (i==0 && wind==1) {
                        UV[k++]=point.u();
                        UV[k++]=point.v();
                    }
                }
            }
        }
        return frames;
    }

    BranchstreamerRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Branchstreamer mob) { return SKIN; }

    @Override public void render(Branchstreamer mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean live=mob.isAddedToLevel();
        float age=Math.floorMod(mob.tickCount+(live?mob.getId()*17:0),PERIOD)+partial;
        draw(age,mob.wet(),live && !mob.held(),yaw,pose,buffers,light,LivingEntityRenderer.getOverlayCoords(mob,0));
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    static void draw(float age,boolean wet,boolean gliding,float yaw,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var frames=wet?RAIN:DRY;
        int tick=Mth.floor(age);
        int index=Math.floorMod(tick,PERIOD);
        float t=age-tick;
        var a=frames[index];
        var b=frames[(index+1)%PERIOD];
        pose.pushPose();
        pose.translate(0,.8,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (gliding) {
            pose.translate(0,-.4,0);
            pose.mulPose(Axis.XP.rotationDegrees(42));
            pose.translate(0,.4,0);
        }
        float scale=SCALE/16;
        pose.scale(scale,-scale,scale);
        var m=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        for (int j=0,k=0;k<UV.length;) {
            float nx=Mth.lerp(t,a[j],b[j]),ny=Mth.lerp(t,a[j+1],b[j+1]),nz=Mth.lerp(t,a[j+2],b[j+2]);
            j+=3;
            for (int corner=0;corner<4;corner++,j+=3,k+=2)
                out.addVertex(m,Mth.lerp(t,a[j],b[j]),Mth.lerp(t,a[j+1],b[j+1]),Mth.lerp(t,a[j+2],b[j+2]))
                        .setColor(-1).setUv(UV[k],UV[k+1]).setOverlay(overlay).setLight(light).setNormal(m,nx,ny,nz);
        }
        pose.popPose();
    }
}
