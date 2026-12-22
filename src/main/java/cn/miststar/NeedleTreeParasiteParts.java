package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.NeedleTreeParasiteGeometry.*;

/** 共用贴树轮廓和面片，鼓动时只更新各层深度。 */
public final class NeedleTreeParasiteParts {
    private static final float[] STILL=depths(0,0);
    private NeedleTreeParasiteParts() {}

    public static void render(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float motion) {
        var pose=stack.last();
        float[] z=motion<=0?STILL:depths(age,Math.min(motion,1));
        for (var q:FACES) {
            vertex(pose,out,q,q.a(),z,light,overlay);
            vertex(pose,out,q,q.b(),z,light,overlay);
            vertex(pose,out,q,q.c(),z,light,overlay);
            vertex(pose,out,q,q.d(),z,light,overlay);
        }
    }

    private static void vertex(PoseStack.Pose pose,VertexConsumer out,Face q,Point p,float[] z,int light,int overlay) {
        out.addVertex(pose,p.x(),p.y(),z[p.layer()]).setColor(-1).setUv(p.u(),p.v())
                .setOverlay(overlay).setLight(light).setNormal(pose,q.nx(),q.ny(),q.nz());
    }
}
