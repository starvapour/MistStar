package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.RuststoneColossusGeometry.*;

public final class RuststoneColossusDisplay {
    private RuststoneColossusDisplay(){}
    // 每块岩体只平移，保留顶点与局部法线，避免每帧重建网格
    private record Face(int part,P a,P b,P c,P d,Vector3f normal) {}
    private static final java.util.List<Face> FACES=new java.util.ArrayList<>();
    static {
        emit((part,a,b,c,d)->{
            var n=delta(b,a).cross(delta(c,a));
            if(n.lengthSquared()>=1e-13f) FACES.add(new Face(part,a,b,c,d,n.normalize()));
        });
    }

    static void render(PoseStack.Pose pose,VertexConsumer stream,int light,int overlay,double cycle) {
        int part=-1;
        V shift=null;
        var n=new Vector3f();
        for (var face:FACES) {
            if (part!=face.part) {
                part=face.part;
                shift=offset(part,cycle);
            }
            pose.normal().transform(n.set(face.normal)).normalize();
            send(pose,stream,light,overlay,n,face.a,shift);
            send(pose,stream,light,overlay,n,face.b,shift);
            send(pose,stream,light,overlay,n,face.c,shift);
            send(pose,stream,light,overlay,n,face.d,shift);
        }
    }
    private static Vector3f delta(P a,P b){
        V d=a.loc(),e=b.loc();
        return new Vector3f((float)(d.x()-e.x()),(float)(d.y()-e.y()),(float)(d.z()-e.z()));
    }
    private static void send(PoseStack.Pose pose,VertexConsumer o,int light,int overlay,Vector3f n,P p,V shift){
        V v=p.loc();
        o.addVertex(pose.pose(),(float)((v.x()+shift.x())/16),(float)((v.y()+shift.y())/16),(float)((v.z()+shift.z())/16))
          .setColor(255,255,255,255).setUv((float)p.u(),(float)p.v())
          .setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
