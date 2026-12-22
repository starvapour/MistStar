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
    private static final int STEPS=24;
    private static final float[][] FRAMES=new float[STEPS][];
    private static final float[] UV;

    static {
        // 波动只改变顶点和法线，所有姿态共享一份纹理坐标
        UV=new float[mesh(0,1).size()*8];
        for (int i=0;i<STEPS;i++) {
            float[] data=FRAMES[i]=new float[UV.length/8*15];
            int j=0,k=0;
            for (var face:mesh(121f*i/STEPS,1)) {
                var n=face.b().p().minus(face.a().p()).cross(face.c().p().minus(face.a().p()));
                if (n.length()>1e-8) n=n.normal();
                data[j++]=(float)n.x();
                data[j++]=(float)n.y();
                data[j++]=(float)n.z();
                for (var point:new Point[]{face.a(),face.b(),face.c(),face.d()}) {
                    data[j++]=(float)point.p().x();
                    data[j++]=(float)point.p().y();
                    data[j++]=(float)point.p().z();
                    UV[k++]=point.u();
                    UV[k++]=point.v();
                }
            }
        }
    }

    BranchstreamerRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Branchstreamer mob) { return SKIN; }

    @Override public void render(Branchstreamer mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=(mob.tickCount%121+partial+mob.getId()%121+121)%121;
        float frame=age*STEPS/121;
        int index=(int)frame%STEPS;
        float t=frame-(int)frame;
        var a=FRAMES[index];
        var b=FRAMES[(index+1)%STEPS];
        pose.pushPose();
        pose.translate(0,mob.getBbHeight(),0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float gust=mob.wet()?24:10;
        float glide=mob.isAddedToLevel() && !mob.held()?42:0;
        pose.mulPose(Axis.XP.rotationDegrees(glide+gust*Mth.sin(age*Mth.TWO_PI/121)));
        float scale=SCALE/16;
        pose.scale(scale,-scale,scale);
        var m=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        for (int j=0,k=0;k<UV.length;) {
            float nx=Mth.lerp(t,a[j],b[j]),ny=Mth.lerp(t,a[j+1],b[j+1]),nz=Mth.lerp(t,a[j+2],b[j+2]);
            j+=3;
            for (int corner=0;corner<4;corner++,j+=3,k+=2)
                out.addVertex(m,Mth.lerp(t,a[j],b[j]),Mth.lerp(t,a[j+1],b[j+1]),Mth.lerp(t,a[j+2],b[j+2]))
                        .setColor(-1).setUv(UV[k],UV[k+1]).setOverlay(overlay).setLight(light).setNormal(m,nx,ny,nz);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
