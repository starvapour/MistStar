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
        var batch=EntityFaces.white(pose,out,light,overlay);
        for (var face:faces) {
            if ((face.surface()!=0)!=lights) continue;
            var a=face.a().p();
            normal.set(face.b().p()).sub(a).cross(edge.set(face.d().p()).sub(a)).normalize();
            batch.normal(normal.x,normal.y,normal.z);
            emit(batch,face.a(),scale);
            emit(batch,face.b(),scale);
            emit(batch,face.c(),scale);
            emit(batch,face.d(),scale);
        }
    }

    private static void emit(EntityFaces batch,PelagicBoxes.Vertex vertex,float scale) {
        var p=vertex.p();
        batch.vertex(p.x*scale,p.y*scale,p.z*scale,vertex.u(),vertex.v());
    }
}
