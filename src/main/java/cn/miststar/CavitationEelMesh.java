package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.CavitationEelGeometry.*;

/** Unregistered client adapter. Lit, opaque QUADS, no glow pass. Caller owns motion and culling. */
public final class CavitationEelMesh {
    private CavitationEelMesh(){}
    public static final String TEXTURE="miststar:textures/entity/cavitation_eel.png";
    public static void render(PoseStack.Pose model,VertexConsumer out,int light,int overlay,
                              float phase,float spread,float burst,float tilt,boolean grounded){
        var boxes=pose(phase,spread,burst,tilt,grounded);
        Vector3f pt=new Vector3f(),n=new Vector3f();
        var xyz=new double[12];
        int face=0;
        for(var b:boxes)for(int f=0;f<6;f++){
            var uv=ATLAS_MAP.get(face++);
            V d=b.axis(f);
            float sign=(f&1)==0?1:-1;
            model.normal().transform(n.set((float)d.x()*sign,(float)d.y()*sign,(float)d.z()*sign)).normalize();
            b.corners(f,xyz);
            for(int k=0;k<4;k++){
                model.pose().transformPosition((float)(xyz[3*k]*UNIT),(float)(xyz[3*k+1]*UNIT),(float)(xyz[3*k+2]*UNIT),pt);
                out.addVertex(pt.x(),pt.y(),pt.z(),0xffffffff,uv.s(k),uv.t(k),overlay,light,n.x(),n.y(),n.z());
            }
        }
    }
}
