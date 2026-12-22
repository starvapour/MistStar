package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.FourarmCurrentSpinnerGeometry.*;

/** One resting mesh. Inflation is linear at each vertex and in the unnormalized face normals. */
final class FourarmCurrentSpinnerParts {
    private record Point(float x,float y,float z,float rise,float u,float v) {
        static Point bake(Vtx vertex) {
            var p=vertex.p();
            float scale=VISUAL_SCALE/16;
            float y=(float)p.y()*scale;
            float rise=y*1.45f*(float)Math.max(0,1-(p.x()*p.x()+p.z()*p.z())/15);
            return new Point((float)p.x()*scale,y,(float)p.z()*scale,rise,vertex.u(),vertex.v());
        }
        Vector3f at(float f) { return new Vector3f(x,y+rise*f,z); }
        void push(PoseStack.Pose s,VertexConsumer out,Vector3f n,int light,int overlay,float fill) {
            out.addVertex(s.pose(),x,y+fill*rise,z).setColor(255,255,255,255)
                .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(n.x,n.y,n.z);
        }
    }
    private record Patch(Point a,Point b,Point c,Point d,Vector3f normal,Vector3f full) {}
    private final List<Patch> patches=new ArrayList<>();
    FourarmCurrentSpinnerParts() {
        for (var f:mesh(pose(0,0))) {
            var a=Point.bake(f.a());
            var b=Point.bake(f.b());
            var c=Point.bake(f.c());
            var normal=b.at(0).sub(a.at(0)).cross(c.at(0).sub(a.at(0)));
            if (normal.lengthSquared()<1e-20f) continue;
            var full=b.at(1).sub(a.at(1)).cross(c.at(1).sub(a.at(1)));
            patches.add(new Patch(a,b,c,Point.bake(f.d()),normal,full));
        }
    }
    void draw(PoseStack stack,VertexConsumer out,int light,int overlay,float fill) {
        var s=stack.last();
        var v=new Vector3f();
        for (var p:patches) {
            v.set(p.normal).lerp(p.full,fill);
            s.normal().transform(v).normalize();
            p.a.push(s,out,v,light,overlay,fill);
            p.b.push(s,out,v,light,overlay,fill);
            p.c.push(s,out,v,light,overlay,fill);
            p.d.push(s,out,v,light,overlay,fill);
        }
    }
}
