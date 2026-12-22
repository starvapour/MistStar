package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import org.joml.Vector3f;

final class PelagicDraw {
    private PelagicDraw() {}

    static void faces(PoseStack.Pose pose,VertexConsumer out,List<PelagicBoxes.Face> faces,float scale,
                      int light,int overlay,boolean lights) {
        var normal=new Vector3f();
        var edge=new Vector3f();
        for (var face:faces) {
            if ((face.surface()!=0)!=lights) continue;
            var a=face.a().p();
            normal.set(face.b().p()).sub(a).cross(edge.set(face.d().p()).sub(a)).normalize();
            emit(pose,out,face.a(),scale,normal,light,overlay);
            emit(pose,out,face.b(),scale,normal,light,overlay);
            emit(pose,out,face.c(),scale,normal,light,overlay);
            emit(pose,out,face.d(),scale,normal,light,overlay);
        }
    }

    private static void emit(PoseStack.Pose pose,VertexConsumer out,PelagicBoxes.Vertex vertex,float scale,
                             Vector3f normal,int light,int overlay) {
        var p=vertex.p();
        out.addVertex(pose,p.x*scale,p.y*scale,p.z*scale).setColor(255,255,255,255)
                .setUv(vertex.u(),vertex.v()).setOverlay(overlay).setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
    }
}
