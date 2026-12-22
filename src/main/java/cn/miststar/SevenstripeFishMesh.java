package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.SevenstripeFishGeometry.*;

final class SevenstripeFishMesh {
    private static final int FRAMES=32;
    private static final int FACE_SIZE=15;
    private static final float[][] CACHE=new float[FRAMES*3][];

    // 平游、加速和离水三组姿态按需共享，鱼群不逐帧重建网格
    private static float[] frame(int mode,int index) {
        int key=mode*FRAMES+index;
        if (CACHE[key]!=null) return CACHE[key];
        double phase=index*Math.PI*2/FRAMES;
        var boxes=pose(phase,.55+.25*Math.sin(phase),mode==1?1:.15,.08*Math.cos(phase),mode==2);
        var vertices=new float[ATLAS_MAP.size()*FACE_SIZE];
        int i=0;
        for (var box:boxes) for (int f=0;f<6;f++) {
            var normal=box.normal(f);
            vertices[i++]=(float)normal.x();
            vertices[i++]=(float)normal.y();
            vertices[i++]=(float)normal.z();
            for (int k=0;k<4;k++) {
                var v=box.corner(f,k);
                vertices[i++]=(float)(v.x()*UNIT);
                vertices[i++]=(float)(v.y()*UNIT);
                vertices[i++]=(float)(v.z()*UNIT);
            }
        }
        return CACHE[key]=vertices;
    }

    static void render(PoseStack.Pose model,VertexConsumer out,int light,int overlay,
                       float age,float speed,boolean grounded) {
        int mode=grounded?2:speed>.45f?1:0;
        float phase=age*FRAMES/20f;
        int index=(int)phase;
        float t=phase-index;
        var a=frame(mode,index%FRAMES);
        var b=frame(mode,(index+1)%FRAMES);
        Vector3f pt=new Vector3f(),n=new Vector3f();
        int i=0;
        for (var uv:ATLAS_MAP) {
            interpolate(n,a,b,i,t);
            model.normal().transform(n).normalize();
            i+=3;
            for (int k=0;k<4;k++,i+=3) {
                interpolate(pt,a,b,i,t);
                model.pose().transformPosition(pt);
                out.addVertex(pt.x(),pt.y(),pt.z(),0xffffffff,uv.s(k),uv.t(k),overlay,light,n.x(),n.y(),n.z());
            }
        }
    }

    private static void interpolate(Vector3f v,float[] a,float[] b,int i,float t) {
        v.set(a[i]+(b[i]-a[i])*t,a[i+1]+(b[i+1]-a[i+1])*t,a[i+2]+(b[i+2]-a[i+2])*t);
    }
}
