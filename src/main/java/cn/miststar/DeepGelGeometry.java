package cn.miststar;

import java.util.ArrayList;
import java.util.List;

final class DeepGelGeometry {
    private DeepGelGeometry() {}

    // 只留下相邻体素之间的外膜，透明材质下不会透出内部隔板
    private static final int[][] GRID={
            {-22,-19,-15,-8,0,8,15,19,22},
            {-20,-16,-10,0,10,16,20},
            {-20,-17,-13,-7,0,7,13,17,20}
    };
    record Corner(int x,int y,int z,float u,float v) {}
    record Panel(int axis,int sign,Corner a,Corner b,Corner c,Corner d) {}
    static final List<Panel> SHELL=bake();

    private static boolean filled(int[] p) {
        int x=Math.min(p[0],7-p[0]),y=Math.min(p[1],5-p[1]),z=Math.min(p[2],7-p[2]);
        return x>=0 && y>=0 && z>=0 && x+z>=2 && (y>0 || x>=2 && z>=2) && x+y+z>=4;
    }

    private static Corner corner(int[] p,int axis,int sign) {
        int u=GRID[axis==0?2:0][axis==0?p[2]:p[0]];
        int v=axis==1?GRID[2][p[2]]:-GRID[1][p[1]];
        return new Corner(p[0],p[1],p[2],((sign<0?32:96)+u)/128f,(21+42*axis+v)/128f);
    }

    private static void side(List<Panel> out,int[] p,int axis,int sign) {
        p[axis]+=sign;
        boolean exposed=!filled(p);
        p[axis]-=sign;
        if(!exposed)return;
        int i=(axis+1)%3,j=(axis+2)%3;
        if(sign>0)p[axis]++;
        var a=corner(p,axis,sign);
        p[i]++;
        var b=corner(p,axis,sign);
        p[j]++;
        var c=corner(p,axis,sign);
        p[i]--;
        var d=corner(p,axis,sign);
        p[j]--;
        if(sign>0)p[axis]--;
        out.add(sign>0?new Panel(axis,sign,a,b,c,d):new Panel(axis,sign,a,d,c,b));
    }

    private static List<Panel> bake() {
        var out=new ArrayList<Panel>();
        int[] p=new int[3];
        for(p[0]=0;p[0]<8;p[0]++)for(p[1]=0;p[1]<6;p[1]++)for(p[2]=0;p[2]<8;p[2]++) {
            if(!filled(p))continue;
            for(int axis=0;axis<3;axis++) {
                side(out,p,axis,-1);
                side(out,p,axis,1);
            }
        }
        return List.copyOf(out);
    }

    // 共用格线让每一对邻面始终严密接合，挤压时沿水平面扩张
    static final class Pose {
        private final float[][] lines={new float[9],new float[7],new float[9]};
        float value(int axis,int index) { return lines[axis][index]; }

        void animate(double cycle) {
            double t=2*Math.PI*cycle;
            double height=.96+.076*Math.sin(t);
            double width=.961/Math.sqrt(height);
            for(int a=0;a<3;a++) {
                double scale=a==1?height:width;
                for(int i=0;i<GRID[a].length;i++) {
                    double offset=.53*Math.sin(t+1.2*a+.32*i);
                    double ripple=.26*Math.cos(2*t-.92*i+.45*a);
                    lines[a][i]=(float)((GRID[a][i]*scale+offset+ripple)/16);
                }
            }
        }
    }
}
