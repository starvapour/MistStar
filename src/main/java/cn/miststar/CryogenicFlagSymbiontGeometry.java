package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Visual study only. Local Y up; -Z forward. One local unit = 1/16 block. */
public final class CryogenicFlagSymbiontGeometry {
    private CryogenicFlagSymbiontGeometry() {}
    public record V(double x, double y, double z) {
        public V add(V v){ return new V(x+v.x,y+v.y,z+v.z); }
        public V mul(double k){ return new V(x*k,y*k,z*k); }
        public V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public double length(){return Math.sqrt(x*x+y*y+z*z);}
        public V unit(){return mul(1/length());}
    }
    public record Box(String name, String paint, V center, V x, V y, V z) {
        public V corner(int i) {
            return center.add(x.mul((i&1)-.5)).add(y.mul(((i>>1)&1)-.5)).add(z.mul(((i>>2)&1)-.5));
        }
    }
    private static final int[][] FACES={{1,3,7,5},{4,6,2,0},{6,7,3,2},{0,1,5,4},{5,7,6,4},{0,2,3,1}};
    public static int index(int face,int corner){return FACES[face][corner];}
    public static int u(int slot,int face){return slot%16*30+face%3*10+1;}
    public static int v(int slot,int face){return slot/16*20+face/3*10+1;}
    private static void box(List<Box> out,String id,String ink,double x,double y,double z,double w,double h,double d){
        out.add(new Box(id,ink,new V(x,y,z),new V(w,0,0),new V(0,h,0),new V(0,0,d)));
    }
    private static void segment(List<Box> out,String id,String ink,V a,V b,double width,double height){
        V d=b.add(a.mul(-1)), ex=new V(d.z,0,-d.x).unit(), ey=d.unit().cross(ex);
        out.add(new Box(id,ink,a.add(b).mul(.5),ex.mul(width),ey.mul(height),d));
    }
    // Along a dorsal fold. Each strip shares its predecessor's moving end.
    private static void strip(List<Box> m,String id,String ink,V p,V a,double u,double v,double dz,
                              double w,double h,double d){
        V b=new V(-a.y,a.x,0);
        m.add(new Box(id,ink,p.add(a.mul(u)).add(b.mul(v)).add(new V(0,0,dz)),
                a.mul(w),b.mul(h),new V(0,0,d)));
    }
    /** Visual fold [0,1]; phase in cycles. Inferred anatomy and colours, not canonical. */
    public static List<Box> pose(double phase,double open){ return pose(phase,open,0); }
    public static List<Box> pose(double phase,double open,double stride){
        if(!Double.isFinite(phase)||!Double.isFinite(open))throw new IllegalArgumentException();
        double t=2*Math.PI*(phase-Math.floor(phase));
        double f=Math.min(1,Math.max(0,open));
        double o=f*f*(3-2*f);
        var m=new ArrayList<Box>();
        box(m,"barrel","body",0,3.18,.5,4.2,2.93,6.2);
        box(m,"chest","under",0,2.77,-1.63,3.64,2.47,3.3);
        box(m,"rump","body",0,3.04,3.52,3.1,2.29,1.79);
        box(m,"haunch","under",0,2.84,4.41,1.89,1.61,1.08);
        box(m,"mane","ridge",0,4.45,.44,3.17,.94,5.8);
        box(m,"spine","dark",0,4.98,.29,1.02,.76,5.82);
        box(m,"hinge","cuff",0,5.23,.41,.59,.61,6.59);
        box(m,"skull","body",0,3.48,-3.56,4.36,2.56,2.98);
        box(m,"brow","ridge",0,4.52,-3.81,3.54,.98,2.86);
        box(m,"bridge","body",0,3.89,-5.11,1.47,1.55,.86);
        box(m,"muzzle","pale",0,2.77,-5.08,2.74,.98,1.35);
        box(m,"tip","dark",0,3.13,-5.64,1.38,.51,.65);
        box(m,"chin","under",0,2.29,-4.52,2.99,.62,1.83);
        for(int side:new int[]{-1,1}){
            String s=side<0?"left":"right";
            box(m,s+"socket","dark",side*1.5,3.7,-4.87,1.35,1.41,.78);
            box(m,s+"eye","eye",side*1.55,3.68,-5.19,.88,.93,.38);
            box(m,s+"cheek","cuff",side*2.14,3.12,-3.83,.54,.68,2.22);
            box(m,s+"crest","ridge",side*2.09,4.36,-3.18,.64,.91,2.18);
            box(m,s+"frill","pale",side*2.21,4.41,-2.25,.39,.62,1.11);
            for(int end:new int[]{-1,1}){
                String limb=s+(end<0?"front":"hind");
                double z=end<0?-1.87:2.53;
                double cycle=t+(side==end?0:Math.PI);
                double step=.76*stride*Math.sin(cycle),lift=.55*stride*Math.max(0,Math.cos(cycle));
                V shoulder=new V(side*1.6,3.21,z);
                V knee=new V(side*3.24,2.32+lift*.45,z+.77*end+step*.45);
                V heel=new V(side*3.03,.5+lift,z-.11+step);
                segment(m,limb+"upper","body",shoulder,knee,1.37,1.36);
                box(m,limb+"joint","ridge",knee.x,knee.y,knee.z,1.14,1.23,1.18);
                segment(m,limb+"lower","dark",knee,heel,.85,.84);
                box(m,limb+"foot","under",heel.x,.33+lift,z-.55+step,1.32,.66,1.76);
                for(int toe:new int[]{-1,1})
                    box(m,limb+"pad"+toe,"cuff",heel.x+.32*toe,.24+lift,z-1.39+step,.49,.42,.79);
            }
            V p=new V(.14*side,5.23,.41);
            for(int k=0;k<3;k++){
                double fold=(k==1?-62:62),spread=(k==1?8:16);
                double a=Math.toRadians(fold+(spread-fold)*o + o*(3.3+1.1*k)*Math.sin(t-k*.83+.36*side));
                V axis=new V(side*Math.cos(a),Math.sin(a),0);
                String band=s+"pleat"+k;
                double depth=6.12-.38*k*k, shift=.54*k;
                strip(m,band,"veil"+k,p,axis,1.475,0,shift,3.025,.18,depth);
                strip(m,band+"leading","trim",p,axis,1.475,0,shift-depth/2,3.01,.26,.37);
                strip(m,band+"trailing","cuff",p,axis,1.475,0,shift+depth/2,3.00,.24,.35);
                strip(m,band+"tab","pale",p,axis,1.49,0,shift+depth/2+.29,1.97-.28*k,.165,.41+.12*k);
                strip(m,band+"rib","rib",p,axis,2.95,0,shift,.32,.34,depth+.36);
                p=p.add(axis.mul(2.95));
            }
        }
        return List.copyOf(m);
    }
}
