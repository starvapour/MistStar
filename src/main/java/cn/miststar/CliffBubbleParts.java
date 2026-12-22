package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.CliffBubbleGeometry.*;

final class CliffBubbleParts {
    private CliffBubbleParts() {}
    private static final int STEPS=64;
    private static final java.util.List<java.util.List<Quad>> FRAMES=java.util.stream.IntStream.rangeClosed(0,STEPS)
            .mapToObj(i->mesh(i/(float)STEPS)).toList();

    static void renderShell(PoseStack stack,VertexConsumer out,int light,int overlay,float press) {
        var ps=stack.last();
        var n=new Vector3f();
        for(var q:FRAMES.get(Math.round(press*STEPS))) {
            var a=q.a();
            var b=q.b();
            var c=q.c();
            float x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z();
            float dx=c.x()-a.x(),dy=c.y()-a.y(),dz=c.z()-a.z();
            n.set(y*dz-z*dy,z*dx-x*dz,x*dy-y*dx);
            ps.normal().transform(n).normalize();
            vertex(ps,out,a,n,light,overlay);
            vertex(ps,out,b,n,light,overlay);
            vertex(ps,out,c,n,light,overlay);
            vertex(ps,out,q.d(),n,light,overlay);
        }
    }

    private static void vertex(PoseStack.Pose ps,VertexConsumer out,Vertex v,Vector3f n,int light,int overlay) {
        float k=SCALE/16;
        out.addVertex(ps.pose(),v.x()*k,v.y()*k,v.z()*k).setColor(-1).setUv(v.u(),v.v())
                .setOverlay(overlay).setLight(light).setNormal(n.x,n.y,n.z);
    }
}
