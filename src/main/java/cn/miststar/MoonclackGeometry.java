package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Y up, -Z forward. Each unit is one centimetre inside the sealed case. */
public final class MoonclackGeometry {
    private MoonclackGeometry() {}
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
    private static void bead(List<Box> m,String k,String ink,V v,double x,double y,double z){
        box(m,k,ink,v.x,v.y,v.z,x,y,z);
    }
    private static V mix(V a,V b,double t){return a.mul(1-t).add(b.mul(t));}
    /** Floating occupant: phase in cycles, look in 0..1 (ocular extension). */
    public static List<Box> pose(double phase,double look){
        if(!Double.isFinite(phase)||!Double.isFinite(look))throw new IllegalArgumentException();
        double t=2*Math.PI*(phase-Math.floor(phase));
        double f=Math.min(1, Math.max(0, look)); f=f*f*(3-2*f);
        List<Box> m=new ArrayList<>(136);
        box(m,"core","shadow",0,10.8,0,8.25,3.75,11.56);
        box(m,"belly","soft",0,9.05,.1,6.85,1.26,10.86);
        box(m,"fore","peach",0,10.68,-6.02,6.19,1.95,1.96);
        box(m,"aft","indigo",0,10.7,6.04,4.92,1.94,1.92);
        for(int side:new int[]{-1,1}){
            box(m,"lip"+side,"soft",side*1.86,10.02,-6.02,2.82,.89,1.74);
            box(m,"edge"+side,"pearl",side*2.91,11.01,-5.92,1.35,1.09,1.64);
            box(m,"lowerRim"+side,"indigo",side*3.16,10.21,-5.53,1.85,1.2,1.45);
            box(m,"fringe"+side,"apricot",side*1.67,11.47,-6.09,2.21,.61,1.74);
            box(m,"rear"+side,"periwinkle",side*2.76,10.66,5.56,1.95,1.43,1.81);
        }
        for(int j=0;j<5;j++){
            double w=new double[]{7.41,10.3,11.1,9.04,6.9}[j],z=2.47*(j-2);
            double h=12.97-Math.abs(j-2)*.55;
            box(m,"plate"+j,j==1||j==3?"periwinkle":"pearl",0,h,z,w,1.56,2.69);
            box(m,"border"+j,"indigo",0,h+.49,z-.94,w*.79,.73,.54);
            box(m,"keel"+j,"apricot",0,h+.74,z-.24,1.18+.42*(4-j),.37,1.78);
            for(int s:new int[]{1,-1}){
                box(m,"lamella"+s+j,j%2==0?"indigo":"periwinkle",s*(w/2-.48),h-.9,z+.27,1.89,2.41,2.24);
                box(m,"ridge"+s+j,"pearl",s*(w/2-.08),h+.34,z-.1,.97,.48,1.27);
            }
        }
        for(int s:new int[]{-1,1}){
            String id=s<0?"L":"R";
            for(int j:new int[]{-1,1}){
                String p=id+(j<0?"f":"b");
                V root=new V(3.32*s,8.85,j*2.95), knee=new V(7.05*s,6.25,j*6.59);
                V ankle=new V(5.78*s,1.04,j*7.63);
                bead(m,p+"hip","indigo",root,1.86,1.95,1.89);
                segment(m,p+"thigh","periwinkle",root,knee,1.13,1.2);
                segment(m,p+"shield","pearl",mix(root,knee,.17),mix(root,knee,.53),1.41,1.39);
                bead(m,p+"joint","apricot",knee,1.34,1.39,1.47);
                segment(m,p+"shin","indigo",knee,ankle,.78,.81);
                segment(m,p+"taper","periwinkle",mix(knee,ankle,.08),mix(knee,ankle,.61),.94,.99);
                bead(m,p+"ankle","peach",ankle,1.42,1.1,1.5);
                box(m,p+"pad","soft",s*5.78,.37,j*7.79,1.98,.74,2.62);
                box(m,p+"toe","peach",s*5.78,.24,j*9.07,1.47,.48,.86);
            }
            String g=id+"e";
            V base=new V(4.28*s,11.2,-5.65);
            bead(m,g+"root","shadow",base,1.9,1.98,2.02);
            V shell=new V(5.68*s,11.48,-6.53);
            bead(m,g+"hood","glass",shell,3.13,2.83,3.34);
            double a=t+s*.72;
            V eye=shell.add(new V(f*s*(4.12+.36*Math.sin(a)),f*(.89+.45*Math.sin(a+.59)),f*(-3.35+.43*Math.cos(a))));
            segment(m,g+"stalk","apricot",base,eye,.69,.78);
            V aim=new V(s*(.26+.31*Math.sin(a)),.05+.21*Math.cos(a),-1).unit();
            segment(m,g+"cup","indigo",eye.add(aim.mul(-.67)),eye.add(aim.mul(.41)),1.91,1.92);
            segment(m,g+"lens","iris",eye.add(aim.mul(.35)),eye.add(aim.mul(.78)),1.44,1.51);
            V pivot=new V(s*2.46,13.22,.27*s);
            for(int k=0;k<4;k++){
                String name=id+"a"+k;
                double wave=Math.sin(t+.83*k+.95*s);
                double rise=Math.toRadians(new double[]{67,19,-34,-66}[k]+wave*(k+1)*2.02+4.8*s);
                double yaw=Math.toRadians(new double[]{-16,-2,42,104}[k]+s*11+8*Math.cos(a+k));
                V dir=new V(s*Math.cos(rise)*Math.cos(yaw),Math.sin(rise),-Math.sin(yaw)*Math.cos(rise));
                V end=pivot.add(dir.mul(6.65));
                double w=1.45-k*.17;
                bead(m,name+"pivot","peach",pivot,w*1.48,w*1.42,w*1.47);
                segment(m,name+"link","shadow",pivot,end,w*.74,w*.78);
                segment(m,name+"scute","periwinkle",mix(pivot,end,.105),mix(pivot,end,.8),w,w*1.06);
                segment(m,name+"pale","pearl",mix(pivot,end,.145),mix(pivot,end,.48),1.13*w,1.18*w);
                segment(m,name+"signal","dot",mix(pivot,end,.54),mix(pivot,end,.609),1.09*w,1.12*w);
                pivot=end;
            }
            bead(m,id+"aPalm","indigo",pivot,1.29,1.52,1.48);
            bead(m,id+"aAux","iris",pivot.add(new V(0,.11,-.8)),.9,.83,.51);
            for(int f0:new int[]{-1,1}){
                V origin=pivot.add(new V(f0*.36,-.57,0));
                segment(m,id+"aDigit"+f0,"apricot",origin,origin.add(new V(.18*f0,-.98,-.45)),.47,.48);
            }
        }
        return List.copyOf(m);
    }
}
