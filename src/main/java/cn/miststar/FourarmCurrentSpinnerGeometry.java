package cn.miststar;

import java.util.List;
import org.joml.Matrix4f;

final class FourarmCurrentSpinnerGeometry {
    static final float SCALE=1f/32;
    static final int CYCLE=96;
    static final List<PelagicBoxes.Face> ARMS=arms();
    static final List<PelagicBoxes.Face> SAC=sac();

    static float sacScale(float fill) {
        return 1+1.16f*fill;
    }

    private static List<PelagicBoxes.Face> arms() {
        var out=new PelagicBoxes(64);
        // The four eyes sit a pixel below the raised shoulder ridges
        out.box(new Matrix4f(),-6,-1,-6,12,2,12,0,0);
        for (int i=0;i<4;i++) {
            var m=new Matrix4f().rotationY((float)(Math.PI*.5*i));
            out.box(m,-3,-2,3,6,1,3,0,16);
            out.box(m,-3,-2,6,6,3,6,20,16);
            out.box(m,3,-1,6,2,2,6,44,16);
            out.box(m,5,-1,7,1,1,3,0,26);
            // The offset tip curls around an open 2 × 2 water port centred at radius 13/32
            out.box(m,-4,-1,12,3,2,2,10,26);
            out.box(m,1,-1,12,2,2,2,22,26);
            out.box(m,-5,-1,14,7,2,2,32,26);
        }
        return out.faces;
    }

    private static List<PelagicBoxes.Face> sac() {
        var out=new PelagicBoxes(64);
        out.box(new Matrix4f(),-3,-2,-3,6,4,6,0,32);
        return out.faces;
    }
}
