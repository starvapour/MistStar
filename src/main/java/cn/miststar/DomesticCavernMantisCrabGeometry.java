package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Local Y up; -Z forward. One local unit = 1/16 block. */
public final class DomesticCavernMantisCrabGeometry {
    private DomesticCavernMantisCrabGeometry() {}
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
    // Keep the broad planes sagittal while striding, even as the ankle passes under the knee.
    // The transverse axis is locked to the body, rather than the horizontal direction of travel.
    private static void scute(List<Box> out,String id,String ink,V root,V axis,
                              double a,double b,double za,double zb,double breadth,double depth){
        V p=root.add(axis.mul(a)).add(new V(0,0,za));
        V q=root.add(axis.mul(b)).add(new V(0,0,zb));
        V e=q.add(p.mul(-1));
        V lateral=new V(-e.y,e.x,0).unit();
        V back=e.unit().cross(lateral);
        out.add(new Box(id,ink,p.add(q).mul(.5),lateral.mul(breadth),back.mul(depth),e));
    }
    private static V tip(V v,double a){
        return new V(v.x,v.y*Math.cos(a)+v.z*Math.sin(a),-v.y*Math.sin(a)+v.z*Math.cos(a));
    }
    /** One cyclic sample. A full bow is a stationary, low-looking pose. */
    public static List<Box> pose(double phase,double walk,double bow){
        if(!Double.isFinite(phase)||!Double.isFinite(walk)||!Double.isFinite(bow))throw new IllegalArgumentException();
        double t=2*Math.PI*(phase-Math.floor(phase));
        double b=Math.min(1,Math.max(0,bow)); b=b*b*(3-2*b);
        double w=Math.min(1,Math.max(0,walk))*(1-b);
        double h=84+.46*Math.sin(t)+w*.41*Math.cos(2*t)-2.5*b;
        ArrayList<Box> m=new ArrayList<>();
        box(m,"under","dark",0,h-2,1,31,13,39);
        box(m,"mantle","jade",0,h+3,2,36,11,33);
        for(int j=0;j<5;j++){
            double z=-14+9*j, y=h+9-Math.abs(j-1.25)*2, r=18-Math.abs(j-1.25)*2.5;
            box(m,"carapace"+j,j<3?"jade":"slate",0,y,z,r*2,8.6,10);
            box(m,"crown"+j,"crest",0,y+3.4,z-.2,r*1.44,3.9,8.6);
            box(m,"boss"+j,"pearl",0,y+5.3,z-1,6-j*.52,1.32,3.9);
            for(int side:new int[]{-1,1}){
                double a=side*(r-.5);
                box(m,"rim"+j+":"+side,"trim",a,y-.3,z+1.6,3.8,3.5,8.2);
                box(m,"flange"+j+":"+side,"slate",a,y-3.1,z+2.3,4.6,4.6,8.8);
            }
        }
        box(m,"tail","dark",0,h-1,24.5,17,9,10);
        box(m,"tailcap","slate",0,h-.1,29,11,6,6.6);
        box(m,"neck","dark",0,h,-17,20,14,10);
        ArrayList<Box> head=new ArrayList<>();
        box(head,"mask","jade",0,1,-9,26,14,16);
        box(head,"brow","crest",0,7,-9,21,5,14);
        box(head,"chin","slate",0,-6,-10,17,6,12);
        box(head,"beak","trim",0,-3,-16,4,5,4);
        box(head,"bridge","pearl",0,4,-16,3,5,3);
        for(int s:new int[]{-1,1}){
            String k=s<0?"lhs":"rhs";
            box(head,k+"cheek","dark",s*9,1,-16,12,12,5.6);
            box(head,k+"arch","trim",s*9,7,-15,11,2.6,6);
            box(head,k+"jaw","jade",s*6,-6,-15,5.8,4.8,6.8);
            double[][] eyes={{6,2,4.8},{11.7,3.6,4},{10.6,-1.6,3.6},{5.1,-3,3},{14.3,-.1,2.8}};
            for(int j=0;j<eyes.length;j++){
                double[] p=eyes[j];
                box(head,k+"eye"+j,"eye",s*p[0],p[1],-18.8,p[2],p[2],p[2]*.91);
            }
            for(int j=0;j<3;j++){
                double wave=Math.sin(t+.8*j)*1.1;
                V base=new V(s*(9.3+j),5.6-j*4.3,-11);
                V bend=new V(s*(19+2*j),11-j*7+wave,-23+j*3);
                V turn=new V(s*(24+3.3*j),12-j*8+wave,-35+j*5);
                V end=new V(s*(25+j*3.7),7-j*9+2*wave,-44+j*6.4);
                segment(head,k+"feeler"+j,"trim",base,bend,1.68,1.62);
                segment(head,k+"filament"+j,"sand",bend,turn,1.28,1.24);
                segment(head,k+"tip"+j,"pearl",turn,end,.86,.88);
            }
        }
        V neck=new V(0,h,-17);
        double pitch=.045+.018*Math.sin(t-.6)+.565*b;
        for(var p:head)m.add(new Box(p.name,p.paint,neck.add(tip(p.center,pitch)),tip(p.x,pitch),tip(p.y,pitch),tip(p.z,pitch)));
        List<Box> ridges=new ArrayList<>();
        for(int s:new int[]{-1,1})for(int j=0;j<3;j++){
            String k=(s<0?"l":"r")+j;
            double a=t+(((s<0?1:0)+j)%2)*Math.PI;
            double lift=w*5.6*Math.pow(Math.max(0,Math.sin(a)),2);
            double z=(j-1)*13;
            V hip=new V(14*s,h-4,z);
            V corner=new V(s*(j==1?45:j==0?40:35),h+3-j*2+lift*.37,z*2.21+2*w*Math.cos(a));
            V foot=new V(s*(j==1?41:j==0?36:32),lift+2.3,z*3.07+w*6*Math.cos(a));
            box(m,k+"base","dark",hip.x,hip.y,hip.z,7,8,8);
            segment(m,k+"sleeve","slate",hip,corner,6.4,7.8);
            segment(m,k+"hull","jade",hip,hip.add(corner.add(hip.mul(-1)).mul(.71)),8,9.2);
            box(m,k+"joint","trim",corner.x,corner.y,corner.z,6.7,7,6.6);
            V diff=foot.add(corner.mul(-1));
            scute(m,k+"stem","dark",corner,diff,0,1,0,0,1.16,2.02);
            scute(m,k+"shell","jade",corner,diff,.034,.377,0,.32,3.28,5.7);
            scute(m,k+"band","sand",corner,diff,.373,.416,.32,.35,3.09,5.31);
            scute(m,k+"lower","slate",corner,diff,.411,.724,.35,.15,2.5,3.87);
            box(m,k+"foot","dark",foot.x,lift+1.52,foot.z,1.06,3.04,1.59);

            // Nested chitin folds. New slots follow all v0.1.0 slots to keep old UVs stable.
            scute(ridges,k+"distal","slate",corner,diff,.712,.89,.15,-.19,1.84,2.72);
            scute(ridges,k+"keel","crest",corner,diff,.067,.36,2.43,4.40,1.79,3.27);
            scute(ridges,k+"crest","jade",corner,diff,.349,.627,4.32,1.37,1.47,3.03);
            scute(ridges,k+"anterior","slate",corner,diff,.105,.514,-2.83,-2.13,1.53,2.15);
            scute(ridges,k+"fold","jade",corner,diff,.441,.79,-1.90,-1.29,1.27,1.61);
            scute(ridges,k+"edge","sand",corner,diff,.521,.907,-2.45,-1.01,.68,.85);
            scute(ridges,k+"instep","dark",corner,diff,.86,.987,-.85,-.32,.94,1.55);
        }
        m.addAll(ridges);
        return List.copyOf(m);
    }
}
