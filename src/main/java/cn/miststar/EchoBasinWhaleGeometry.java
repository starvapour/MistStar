package cn.miststar;

import java.util.List;
import org.joml.Matrix4f;
import static cn.miststar.PelagicBoxes.joint;

final class EchoBasinWhaleGeometry {
    static final float ADULT_SCALE=1f, VISUAL_SCALE=1f;

    static Matrix4f[] pose(double tick,double amount) {
        return joints(tick/160,amount,false);
    }

    static Matrix4f[] joints(double phase,double amount,boolean calf) {
        float t=(float)(phase*2*Math.PI);
        float stroke=(float)amount;
        Matrix4f[] parts=new Matrix4f[8];
        var chest=new Matrix4f().rotateX(.015f*stroke*wave(t));
        parts[0]=chest;
        // A dorsoventral stroke reaches the flukes after the peduncle
        parts[1]=joint(chest,0,0,calf?12:20,.103f*stroke*wave(t-.35f),0,0);
        parts[2]=joint(parts[1],0,0,calf?29:48,.162f*stroke*wave(t-1.24f),0,0);
        parts[3]=joint(parts[2],0,0,calf?45:74,.195f*stroke*wave(t-2.21f),0,0);
        for (int i=0;i<2;i++) {
            int side=2*i-1;
            float sweep=.39f+.075f*stroke*wave(t+.6f);
            float lift=.17f+.134f*stroke*wave(t*2+.4f*side);
            parts[4+i]=joint(chest,side*(calf?20:22),7,calf?-14:-24,0,-side*sweep,side*lift);
            parts[6+i]=joint(parts[3],side*4,0,calf?51:83,0,-side*.22f,side*.054f*stroke*wave(t-2.7f));
        }
        return parts;
    }

    private static float wave(float t) {
        return (float)Math.sin(t);
    }

    static List<PelagicBoxes.Face> mesh(Matrix4f[] joints) {
        var model=new PelagicBoxes(512);
        PelagicArt.whale(model,joints);
        return model.faces;
    }
}
