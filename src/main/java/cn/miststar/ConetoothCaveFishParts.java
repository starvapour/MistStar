package cn.miststar;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.ConetoothCaveFishGeometry.*;

/** Opaque body-only art adapter. No game entity registration, physics, bite behavior, capture or environmental rendering. */
public final class ConetoothCaveFishParts {
    private ConetoothCaveFishParts(){}
    public static List<Face> visual(double frame,double amount){return mesh(pose(frame,amount));}
    public static void draw(PoseStack stack,VertexConsumer out,List<Face> mesh,int light,int overlay){
        var s=stack.last();
        for(var f:mesh){
            var n=f.b().p().sub(f.a().p()).cross(f.c().p().sub(f.a().p()));
            if(n.len()<1e-8)continue;
            var k=n.mul(1/n.len());
            var v=s.normal().transform(new Vector3f((float)k.x(),(float)k.y(),(float)k.z())).normalize();
            push(s,out,f.a(),v,light,overlay);push(s,out,f.b(),v,light,overlay);
            push(s,out,f.c(),v,light,overlay);push(s,out,f.d(),v,light,overlay);
        }
    }
    private static void push(PoseStack.Pose s,VertexConsumer out,Vtx p,Vector3f n,int light,int overlay){
        float scale=VISUAL_SCALE/16;var q=p.p();
        out.addVertex(s.pose(),(float)q.x()*scale,(float)q.y()*scale,(float)q.z()*scale).setColor(255,255,255,255)
           .setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
