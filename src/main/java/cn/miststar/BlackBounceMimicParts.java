package cn.miststar;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.BlackBounceMimicGeometry.*;

/** Opaque body-only art adapter. No game entity registration, physics, sound, floor contact, selection logic or terrain rendering. */
public final class BlackBounceMimicParts {
    private BlackBounceMimicParts(){}
    record Surface(Face face,Vector3f normal) {}
    static List<Surface> bake(double squeeze) {
        var result=new java.util.ArrayList<Surface>();
        for (var f:mesh(new State(.5,0,squeeze))) {
            var n=f.b().p().sub(f.a().p()).cross(f.c().p().sub(f.a().p()));
            if (n.len()<1e-8) continue;
            result.add(new Surface(f,new Vector3f((float)n.x(),(float)n.y(),(float)n.z()).normalize()));
        }
        return List.copyOf(result);
    }
    public static void draw(PoseStack stack,VertexConsumer out,List<Surface> mesh,int light,int overlay){
        var s=stack.last();
        var v=new Vector3f();
        for(var surface:mesh){
            var f=surface.face();
            s.normal().transform(v.set(surface.normal())).normalize();
            push(s,out,f.a(),v,light,overlay);push(s,out,f.b(),v,light,overlay);
            push(s,out,f.c(),v,light,overlay);push(s,out,f.d(),v,light,overlay);
        }
    }
    private static void push(PoseStack.Pose s,VertexConsumer out,Vertex p,Vector3f n,int light,int overlay){
        float scale=VISUAL_SCALE/16;var q=p.p();
        out.addVertex(s.pose(),(float)q.x()*scale,(float)q.y()*scale,(float)q.z()*scale).setColor(255,255,255,255)
           .setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
