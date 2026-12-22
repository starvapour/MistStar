package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Unregistered non-emissive client mesh. The consumer must render normal entity QUADS. */
public final class KnotfishMesh {
    private KnotfishMesh(){}
    public static final String TEXTURE="miststar:textures/entity/knotfish.png";

    /** Use this once in a normal lit pass; wrap is a visual pose, not a triggered game action.
     * No fullbright override or effects. Pose already carries object/world placement. */
    public static void render(PoseStack.Pose pose, VertexConsumer out, int packedLight,int packedOverlay,
                              float wrap,float tick,float motion) {
        drawFrame(pose,out,packedLight,packedOverlay,KnotfishGeometry.frame(wrap,tick,motion));
    }
    public static void drawFrame(PoseStack.Pose pose, VertexConsumer out, int packedLight,int packedOverlay,
                                 KnotfishGeometry.Snapshot frame) {
        float scale=KnotfishGeometry.SCALE;
        Vector3f position=new Vector3f(),normal=new Vector3f();
        for(var face:frame.quads())for(int k=0;k<4;k++){
            int i=face.vertex(k);
            var p=frame.positions().get(i);var n=frame.normals().get(i);var uv=face.uv(k);
            pose.pose().transformPosition((float)(p.x()*scale),(float)(p.y()*scale),(float)(p.z()*scale),position);
            pose.normal().transform(normal.set((float)n.x(),(float)n.y(),(float)n.z())).normalize();
            out.addVertex(position.x(),position.y(),position.z(),0xFFFFFFFF,uv.u(),uv.v(),packedOverlay,packedLight,
                          normal.x(),normal.y(),normal.z());
        }
    }
}
