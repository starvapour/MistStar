package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Client-independent art. +Y up, nose toward -Z; one unit is 1/24 block.
 * The movement parameters describe a pose only, not game AI or a spawn event. */
public final class SevenstripeFishGeometry {
    private SevenstripeFishGeometry() {}
    public static final int ATLAS=256;
    public static final double UNIT=1.0/24;
    public record V(double x, double y, double z) {
        public V plus(V a){return new V(x+a.x,y+a.y,z+a.z);}
        public V minus(V a){return new V(x-a.x,y-a.y,z-a.z);}
        public V times(double d){return new V(x*d,y*d,z*d);}
        public V cross(V a){return new V(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        public double dot(V a){return x*a.x+y*a.y+z*a.z;}
        public double norm(){return Math.sqrt(dot(this));}
        V yaw(double a){return new V(x*Math.cos(a)+z*Math.sin(a),y,z*Math.cos(a)-x*Math.sin(a));}
        V pitch(double p){return new V(x,y*Math.cos(p)-z*Math.sin(p),y*Math.sin(p)+z*Math.cos(p));}
    }
    private static final V X=new V(1,0,0), Y=new V(0,1,0), Z=new V(0,0,1);
    public record Box(String name,V center,V x,V y,V z,double w,double h,double d) {
        public V normal(int f){return switch(f){case 0->x;case 1->x.times(-1);case 2->y;case 3->y.times(-1);case 4->z;case 5->z.times(-1);default->throw new IllegalArgumentException();};}
        // Winding: UV top-left, bottom-left, bottom-right, top-right.
        public V corner(int f,int k){
            double a=k<2?-.5:.5,b=k==0||k==3?-.5:.5;
            return switch(f){
                case 0,1->center.plus(x.times(f==0?w*.5:-w*.5)).plus(z.times(f==0?-a*d:a*d)).plus(y.times(-b*h));
                case 2,3->center.plus(y.times(f==2?h*.5:-h*.5)).plus(x.times(a*w)).plus(z.times(f==2?b*d:-b*d));
                case 4,5->center.plus(z.times(f==4?d*.5:-d*.5)).plus(x.times(f==4?a*w:-a*w)).plus(y.times(-b*h));
                default->throw new IllegalArgumentException();};
        }
        public int uSize(int f){return Math.max(2,(int)Math.ceil((f<2?d:w)*2.5));}
        public int vSize(int f){return Math.max(2,(int)Math.ceil((f==2||f==3?d:h)*2.5));}
        Box move(V offset,double pitch){return new Box(name,center.plus(offset).pitch(pitch),
            x.pitch(pitch),y.pitch(pitch),z.pitch(pitch),w,h,d);}
    }
    private static final class Body {
        final List<Box> boxes=new ArrayList<>();
        V base=new V(0,0,0); double yaw=0,pitch=0;
        V rot(V a){return a.pitch(pitch).yaw(yaw);}
        void box(String id,double x,double y,double z,double w,double h,double d){
            box(id,x,y,z,w,h,d,0);
        }
        void box(String id,double x,double y,double z,double w,double h,double d,double spin){
            boxes.add(new Box(id,base.plus(rot(new V(x,y,z))),rot(X.yaw(spin)),rot(Y),rot(Z.yaw(spin)),w,h,d));
        }

        // Each paired fin swings from a fixed pivot at the lower edge of the gill.
        void fin(int s,double opening){
            double a=s*(.16+.74*opening);
            V p=new V(0,0,1.04).yaw(a);
            box("pectoral"+s,s*1.88+p.x,-.48,p.z-2.75,.54,1.42,2.68,a);
            p=new V(0,0,2.53).yaw(a);
            box("brush"+s,s*1.88+p.x,-.59,p.z-2.75,.36,.88,1.04,a);
        }
    }
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    /** phase/tilt in radians, spread and burst in [0,1]. Display-only contact if grounded. */
    public static List<Box> pose(double phase,double spread,double burst,double tilt,boolean grounded){
        if(!Double.isFinite(phase+spread+burst+tilt))throw new IllegalArgumentException("pose");
        spread=clamp(spread);burst=clamp(burst);
        Body b=new Body();
        b.box("flank",0,.04,-.44,4.24,5.24,6.84);
        b.box("nape",0,2.45,-1.15,2.84,1.25,6.88);
        b.box("belly",0,-2.35,-.68,3.08,1.2,5.28);
        b.box("skull",0,.06,-5,3.86,4.59,3.56);
        b.box("muzzle",0,-.02,-7.26,3.17,2.76,1.81);
        b.box("mouth",0,-.24,-8.03,2.64,.43,.85);
        b.box("chin",0,-.89,-7.41,2.65,.93,1.91);
        for(int s:new int[]{-1,1}){
            b.box("eye"+s,s*1.924,.62,-5.76,.37,1.42,1.45);
            b.box("gill"+s,s*1.91,-.16,-3.98,.57,3.65,1.24);
            b.box("rim"+s,s*2.11,-.10,-3.52,.26,2.67,.44);
            b.fin(s,clamp(spread+.13*Math.sin(phase+.4)));
            b.box("pelvic"+s,s*.79,-3.06,.41,.53,.68,1.89);
        }
        b.box("dorsalBase",0,3.26,-.25,.83,1.02,4.71);
        b.box("dorsalSail",0,3.94,-1.00,.51,1.03,2.74);
        b.box("dorsalTip",0,4.66,-.54,.42,.55,1.29);
        b.box("rump",0,.00,3.58,3.58,4.46,2.13);
        b.box("keel",0,-2.33,2.89,.64,1.22,2.48);
        b.box("finlet",0,2.27,3.83,.54,1.36,1.07);
        // Hinges accumulate translation along the current tangent, never drift apart.
        b.base=new V(0,0,4.27);
        for(int i=0;i<3;i++){
            b.yaw=(.115+.112*i+.067*burst)*Math.sin(phase-.73*i);
            b.pitch=.052*Math.cos(phase-.55*i);
            double len=new double[]{1.88,1.61,1.30}[i];
            b.box("peduncle"+i,0,0,len*.5,new double[]{2.69,1.94,1.34}[i],
                new double[]{3.48,2.48,1.76}[i],len+.46);
            if(i==0)b.box("rudder",0,-1.65,.80,.47,1.12,1.74);
            b.base=b.base.plus(b.rot(new V(0,0,len)));
        }
        b.yaw+=(.21+.12*burst)*Math.sin(phase-2.16);
        b.box("fork",0,0,.25,.94,2.96,1.52);
        for(int s:new int[]{-1,1}){
            b.box("lobe"+s,0,s*1.54,1.19,.68,1.91,1.81);
            b.box("streamer"+s,0,s*2.46,2.17,.43,1.22,1.58);
            b.box("flash"+s,0,s*3.08,2.96,.34,.69,.96);
        }
        List<Box> out=new ArrayList<>();
        V center=new V(0,0,-1.95);
        double low=Double.POSITIVE_INFINITY;
        for(Box p:b.boxes){
            Box m=p.move(center,tilt);out.add(m);
            low=Math.min(low,m.center.y-(Math.abs(m.x.y)*m.w+Math.abs(m.y.y)*m.h+Math.abs(m.z.y)*m.d)*.5);
        }
        if(grounded){
            V raise=Y.times(-low);
            out.replaceAll(box->box.move(raise,0));
        }
        return List.copyOf(out);
    }
    public record UV(int u,int v,int w,int h){
        public float s(int k){return (u+(k<2?.03f:w-.03f))/ATLAS;}
        public float t(int k){return (v+(k==0||k==3?.03f:h-.03f))/ATLAS;}
    }
    public static final List<UV> ATLAS_MAP=map();
    private static List<UV> map(){
        int u=1,v=1,row=0; List<UV> list=new ArrayList<>();
        for(Box b:pose(0,0,0,0,false))for(int f=0;f<6;f++){
            int w=b.uSize(f),h=b.vSize(f);
            if(u+w+1>ATLAS){u=1;v+=row+2;row=0;}
            if(v+h+1>ATLAS)throw new IllegalStateException("UV overflow");
            list.add(new UV(u,v,w,h));u+=w+2;row=Math.max(row,h);
        }
        return List.copyOf(list);
    }
}
