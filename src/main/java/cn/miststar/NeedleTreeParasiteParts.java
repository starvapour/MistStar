package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.NeedleTreeParasiteGeometry.*;

/** Optional client-only attachment drawing, no entity or block/host registration. */
public final class NeedleTreeParasiteParts {
    private static final java.util.List<Face> STILL=mesh(0,0);
    private NeedleTreeParasiteParts(){}
    /** Supply an already oriented parent frame whose local Z=0 aligns to a visual attachment plane.
        Nothing is sought, modified, or simulated; motion is only a caller-controlled depth easing.
        Both skin and seat use the provided scene light and the same opaque atlas. */
    public static void render(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float motion){
        var p=stack.last();
        for(var q:motion==0?STILL:mesh(age,motion)){
            var c=q.b().p().minus(q.a().p()).cross(q.c().p().minus(q.a().p()));
            if(c.length()<1e-8)continue;
            var n=p.normal().transform(new Vector3f((float)c.x(),(float)c.y(),(float)c.z())).normalize();
            vertex(p,out,q.a(),n,light,overlay);vertex(p,out,q.b(),n,light,overlay);
            vertex(p,out,q.c(),n,light,overlay);vertex(p,out,q.d(),n,light,overlay);
        }
    }
    private static void vertex(PoseStack.Pose m,VertexConsumer o,Point p,Vector3f normal,int light,int overlay){
        float k=SCALE/16;
        o.addVertex(m.pose(),(float)p.p().x()*k,(float)p.p().y()*k,(float)p.p().z()*k)
            .setColor(255,255,255,255).setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(normal.x(),normal.y(),normal.z());
    }
}
