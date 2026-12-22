package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Unregistered non-emissive client mesh. The consumer must render normal entity QUADS. */
public final class MottledPlainVultureMesh {
    private MottledPlainVultureMesh(){}
    public static final String TEXTURE="miststar:textures/entity/mottled_plain_vulture.png";

    /** Use this once in a normal lit pass; bank and stroke are local visual poses, not a triggered game action.
     * No fullbright override or effects. Pose already carries object/world placement. */
    public static void render(PoseStack.Pose pose, VertexConsumer out, int packedLight,int packedOverlay,
                              float age,float bank,float stroke,float rest) {
        var frame=MottledPlainVultureGeometry.frame(age,bank,stroke,rest);
        float scale=MottledPlainVultureGeometry.SCALE;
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
