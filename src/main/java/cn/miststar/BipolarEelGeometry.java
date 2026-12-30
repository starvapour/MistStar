package cn.miststar;

import java.util.List;
import org.joml.Vector3f;

final class BipolarEelGeometry {
    static final float SCALE=1f/32;
    static final int CYCLE=37;
    static final int TURN_CYCLE=4*CYCLE;

    // Each right-angle bend has a shared mitre. The two skins stay joined at both rims.
    private record Joint(int x,int z,int nx,int nz) {}
    private static final Joint[] PATH={
        new Joint(22,0,1,0),new Joint(22,8,1,1),new Joint(13,8,1,1),new Joint(13,16,1,1),
        new Joint(0,16,0,1),new Joint(-12,16,-1,1),new Joint(-12,7,-1,1),new Joint(-22,7,-1,1),
        new Joint(-22,0,-1,0),new Joint(-22,-8,-1,-1),new Joint(-14,-8,-1,-1),new Joint(-14,-15,-1,-1),
        new Joint(0,-15,0,-1),new Joint(11,-15,1,-1),new Joint(11,-7,1,-1),new Joint(22,-7,1,-1)
    };

    record Snapshot(List<PelagicBoxes.Face> faces) {}

    // 每台渲染器独立持有一圈网格。面与 UV 固定，两层表皮共用的转角逐帧原位更新
    static final class Rig {
        private final Vector3f[][] corners=new Vector3f[PATH.length][4];
        private final Snapshot mesh;

        Rig() {
            for (var row:corners) for (int i=0;i<row.length;i++) row[i]=new Vector3f();
            mesh=skin(corners);
        }

        Snapshot pose(float age,float motion,float flip) {
            bend(corners,age,motion,flip);
            return mesh;
        }
    }

    private static final double[] PHASE=new double[PATH.length],WIDTH=new double[PATH.length];
    static {
        for (int i=0;i<PATH.length;i++) {
            PHASE[i]=i*Math.PI*2/PATH.length;
            WIDTH[i]=5.15+.32*Math.cos(PHASE[i]*3-.4);
        }
    }

    static Snapshot frame(float age,float motion,float flip) {
        return new Rig().pose(age,motion,flip);
    }

    private static void bend(Vector3f[][] corners,float age,float motion,float flip) {
        double tick=age%CYCLE*Math.PI*2/CYCLE;
        double turn=Math.PI*flip*flip*(3-2*flip);
        double wave=Math.sin(turn);
        for (int i=0;i<PATH.length;i++) {
            Joint p=PATH[i];
            double phase=PHASE[i];
            double bend=(1-.95*wave)*motion*(2.2*Math.sin(2*phase-tick)+.85*Math.cos(phase+tick));
            // The leading side turns first. The centre stays open even halfway through the roll.
            double twist=turn+.51*wave*p.z/16;
            double c=Math.cos(twist),s=Math.sin(twist);
            double width=WIDTH[i];
            for (int j=0;j<4;j++) {
                double radial=j%2==0?-width:width;
                double height=j<2?-2:2;
                double r=radial*c-height*s;
                corners[i][j].set((float)(p.x+p.nx*r),(float)(bend+radial*s+height*c),(float)(p.z+p.nz*r));
            }
        }
    }

    private static Snapshot skin(Vector3f[][] corners) {
        var ring=new PelagicBoxes(256);
        int u=0;
        for (int i=0;i<PATH.length;i++) {
            int next=(i+1)%PATH.length;
            int length=Math.abs(PATH[i].x-PATH[next].x)+Math.abs(PATH[i].z-PATH[next].z);
            var a=corners[i];
            var b=corners[next];
            ring.quad(a[1],b[1],b[0],a[0],u,0,length,11,0);
            ring.quad(a[2],b[2],b[3],a[3],u,12,length,11,0);
            ring.quad(a[0],b[0],b[2],a[2],u,24,length,4,0);
            ring.quad(a[3],b[3],b[1],a[1],u,28,length,4,0);
            u+=length;
        }
        return new Snapshot(ring.faces);
    }
}
