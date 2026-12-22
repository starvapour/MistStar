package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static cn.miststar.PelagicBoxes.joint;

final class PelagicWindDancerGeometry {
    static final float SCALE=1f/32;

    static final class Surface {
        static final int GLAND=1;
    }

    record Snapshot(List<PelagicBoxes.Face> quads,List<Vector3f> wingAnchors) {
        List<Vector3f> positions() {
            var corners=new ArrayList<Vector3f>(quads.size()*4);
            for (var face:quads) {
                corners.add(face.a().p());
                corners.add(face.b().p());
                corners.add(face.c().p());
                corners.add(face.d().p());
            }
            return corners;
        }
    }

    static Snapshot frame(float tick,float spread) {
        float t=(float)(tick*Math.PI*2/48);
        var parts=new Matrix4f[8];
        var anchors=new ArrayList<Vector3f>(8);
        var body=new Matrix4f().scaling(-1,-1,1);
        parts[0]=body;
        for (int i=0;i<2;i++) {
            int side=i*2-1;
            for (int blade=0;blade<3;blade++) {
                float z=-7.5f+7*blade;
                float phase=t-blade*.88f+.28f*side;
                float sweep=.13f+blade*.084f+.39f*(1-spread)+.04f*(float)Math.sin(phase);
                float roll=.043f+.087f*(float)Math.cos(phase);
                float pitch=.09f*(float)Math.sin(phase);
                var wing=joint(body,4*side,.5f,z,pitch,-side*sweep,side*roll);
                parts[1+2*blade+i]=wing;
                anchors.add(wing.transformPosition(new Vector3f(4*side,.5f,z)));
                if (blade==0) anchors.add(wing.transformPosition(new Vector3f(21*side,.5f,z)));
            }
        }
        parts[7]=joint(body,0,0,7,.1f*(float)Math.sin(t-.6f),.18f*(float)Math.sin(t*2),0);
        var model=new PelagicBoxes(128);
        PelagicArt.wind(model,parts);
        // Four dim glands, just under the belly, follow the whole fish as it banks
        for (int x=-2;x<=2;x+=4) {
            for (int z=-5;z<=3;z+=8) {
                float y=-3.04f;
                model.quad(new Vector3f(x-1,y,z-2),new Vector3f(x+1,y,z-2),
                        new Vector3f(x+1,y,z+2),new Vector3f(x-1,y,z+2),9,0,3,3,Surface.GLAND);
            }
        }
        return new Snapshot(model.faces,anchors);
    }
}
