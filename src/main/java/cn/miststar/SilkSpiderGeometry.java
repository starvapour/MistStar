package cn.miststar;

import java.util.ArrayList;
import java.util.List;

// 局部正 Y 向上，负 Z 朝前
final class SilkSpiderGeometry {
    private SilkSpiderGeometry() {}
    static final int FRAMES=12;
    static final double UNIT=1.0/48;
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
    public static int u(int slot,int face){return slot%8*30+face%3*10+1;}
    public static int v(int slot,int face){return slot/8*20+face/3*10+1;}
    private static void box(List<Box> out,String id,String ink,double x,double y,double z,double w,double h,double d){
        out.add(new Box(id,ink,new V(x,y,z),new V(w,0,0),new V(0,h,0),new V(0,0,d)));
    }
    private static void segment(List<Box> out,String id,String ink,V a,V b,double width,double height){
        V d=b.add(a.mul(-1)), ex=new V(d.z,0,-d.x).unit(), ey=d.unit().cross(ex);
        out.add(new Box(id,ink,a.add(b).mul(.5),ex.mul(width),ey.mul(height),d));
    }
    // 伏守时降下前身，后腹微抬，前足摸索而后两对足稳住
    public static List<Box> pose(int frame){
        int mode=frame/FRAMES;
        double t=2*Math.PI*(frame%FRAMES)/FRAMES, k=mode==1?1:0, low=mode==2?1:0;
        double bob=.105*Math.cos(2*t), y=3.35+bob-.74*low;
        var m=new ArrayList<Box>(72);
        box(m,"thorax","pine",0,y,-1.1,4.30,2.85,4.15);
        box(m,"face","jade",0,y+.11,-3.25,3.86,2.38,1.96);
        box(m,"brow","sage",0,y+1.30,-2.88,3.60,.42,2.15);
        box(m,"waist","coal",0,y+.09,.97,2.61,2.16,1.74);
        double a=y+.68+.14*Math.sin(t)+low*(.95+.20*Math.sin(2*t));
        box(m,"mantle","moss",0,a,3.41,5.24,3.76,4.42);
        box(m,"saddle","saddle",0,a+1.99,3.55,4.04,.64,3.47);
        box(m,"tail","jade",0,a-.12,5.73,3.9,2.55,1.06);
        box(m,"keel","coal",0,a-1.87,3.38,3.86,.48,3.13);
        for(int side:new int[]{-1,1}){
            String p=side<0?"l":"r";
            box(m,p+"eye","amber",side*.74,y+.17,-4.30,.96,1.10,.42);
            box(m,p+"pupil","ink",side*.71,y+.20,-4.51,.56,.79,.15);
            box(m,p+"glint","milk",side*.71-.12,y+.41,-4.61,.21,.22,.12);
            box(m,p+"ocellus","gold",side*1.54,y+.57,-4.23,.39,.41,.29);
            box(m,p+"palp","sage",side*.81,y-.96,-4.22+.1*Math.sin(t+side),.61,.63,.99);
            box(m,p+"flank","sage",side*2.65,a+.1,3.55,.49,2.22,3.24);
            box(m,p+"spinner","gold",side*.67,a-.76,6.33,.84,.92,.92);
            box(m,p+"aperture","ink",side*.66,a-.82,6.77,.47,.44,.23);
            for(int j=0;j<4;j++){
                String n=p+j;
                double wave=t+(j%2==0?0:Math.PI)+(side<0?Math.PI:0);
                double stride=k+(j==0?.53*low:0);
                double dz=stride*Math.sin(wave), h=stride*Math.pow(Math.max(0,Math.cos(wave)),2);
                V base=new V(side*1.88,y-.23,-2.47+1.06*j);
                double[] reach={5.19,6.84,6.48,5.76}, lead={-6.07,-2.53,1.49,5.53};
                V knee=new V(side*(reach[j]-.96),4.75-1.19*low+.32*h+.17*(j%2)+bob,(base.z+lead[j]*2)/3+.38*dz);
                V ankle=new V(side*reach[j],1.15+.81*h,lead[j]+.64*dz);
                V toe=new V(side*(reach[j]+.86),.24+.83*h,ankle.z+.25*(j-1.5));
                segment(m,n+"thigh","jade",base,knee,.75,.75);
                box(m,n+"knee","amber",knee.x,knee.y,knee.z,.94,.96,.92);
                segment(m,n+"leg","pine",knee,ankle,.62,.65);
                box(m,n+"ankle","sage",ankle.x,ankle.y,ankle.z,.72,.75,.7);
                segment(m,n+"tarsus","coal",ankle,toe,.46,.41);
                box(m,n+"foot","coal",toe.x,toe.y,toe.z,.71,.48,.73);
            }
        }
        return List.copyOf(m);
    }

    record Face(V[] corners,V normal,int u,int v) {}
    static Face[] bake(int frame){
        var boxes=pose(frame);
        var faces=new Face[boxes.size()*6];
        for(int i=0;i<boxes.size();i++){
            var b=boxes.get(i);
            for(int f=0;f<6;f++){
                var n=(f<2?b.x():f<4?b.y():b.z()).unit().mul((f&1)==0?1:-1);
                var corners=new V[4];
                for(int j=0;j<4;j++)corners[j]=b.corner(index(f,j)).mul(UNIT);
                faces[6*i+f]=new Face(corners,n,u(i,f),v(i,f));
            }
        }
        return faces;
    }
}
