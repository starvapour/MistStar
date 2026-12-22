package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Visual archive 0.1.0. Local pixels, +Y up, snout faces -Z, ground Y=0. */
public final class IslandLizardGeometry {
    private IslandLizardGeometry() {}
    public static final int ATLAS = 256;
    public record Box(String id, String finish, double x,double y,double z,int w,int h,int d,int u,int v) {}
    private static final class Rig {
        final List<Box> out = new ArrayList<>();
        int u=1,v=1,row=0;
        void put(String id,String material,double cx,double y,double cz,int w,int h,int d) {
            int tw = (w+d)*2, th=d+h;
            if (u+tw+1>ATLAS) {u=1;v+=row+2;row=0;}
            if (v+th+1>ATLAS) throw new IllegalStateException("atlas");
            out.add(new Box(id,material,cx-w*.5,y,cz-d*.5,w,h,d,u,v));
            u+=tw+2;row=Math.max(row,th);
        }
    }
    public static List<Box> pose(double cycle,double strength,double time) {
        Rig r=new Rig();
        double a=Math.max(0,Math.min(1,strength)), p=cycle * Math.PI * 2;
        double nod=.24*(1-a)*Math.sin(time*.12)+.18*a*Math.sin(p*2);
        r.put("barrel","flank",0,2,0,8,5,12);
        r.put("keel","belly",0,1,0,6,1,10);
        r.put("withers","ridge",0,7,-3,6,1,6);
        r.put("rump","ridge",0,7,3,6,1,6);
        for(int i=0;i<4;i++) r.put("mantle"+i,i%2==0?"brass":"jade",0,8,-4.5+3*i,4,1,2);
        r.put("collar","throat",0,3,-7,6,4,2);
        r.put("skull","ridge",0,3+nod,-10,8,5,4);
        r.put("chin","belly",0,2+nod,-11,6,1,6);
        r.put("muzzle","nose",0,3+nod,-13.5,6,3,3);
        r.put("frontal","brass",0,8+nod,-10,4,1,3);
        for (int s:new int[]{-1,1}) {
            String k=(s<0?"L":"R");
            r.put("eye"+k,"eye",4.5*s,5+nod,-11,1,2,2);
            r.put("brow"+k,"jade",4.5*s,7+nod,-10.5,1,1,3);
            r.put("fin"+k,"jade",4.5*s,3+nod,-8.5,1,3,3);
            r.put("fan"+k,"aqua",5.5*s,4+nod,-8,1,2,2);
            r.put("chevron"+k,"brass",5.5*s,6+nod,-8.5,1,1,1);
            r.put("temple"+k,"aqua",3*s,8+nod,-9.5,2,1,3);
            r.put("stripe"+k,"jade",s*4.5,5,0,1,1,5);
            for(int i=0;i<3;i++) r.put("scute"+k+i,"brass",4.5*s,6,-2+i*2,1,1,1);
            for(int end:new int[]{-1,1}) {
                String part=k+(end<0?"Fore":"Hind");
                double t=cycle+(s<0?0:.5)+(end<0?.25:0);
                t-=Math.floor(t);
                double lift=0, zShift;
                if(t<.25) {
                    double swing=t*4;
                    lift=.8*a*Math.pow(Math.sin(Math.PI*swing),2);
                    zShift=.96*a*Math.cos(Math.PI*swing);
                } else zShift=.96*a*(2*(t-.25)/.75-1);
                double z=end*4.5;
                r.put("upper"+part,"flank",5*s,3,z,2,2,3);
                r.put("elbow"+part,"ridge",6.5*s,2+lift,z+.45*zShift,1,2,2);
                r.put("wrist"+part,"throat",6.5*s,1+lift,z+zShift,1,1,2);
                r.put("pad"+part,"jade",6*s,lift,z+zShift,2,1,2);
                r.put("outer"+part,"aqua",7.5*s,lift,z+zShift-.5,1,1,3);
                r.put("toe"+part,"brass",6.5*s,lift,z+zShift-1.5,1,1,1);
            }
        }
        double x=0;
        for(int i=0;i<6;i++) {
            x+=(a*.96*Math.sin(p-i*.56)+(1-a)*.44*Math.sin(.076*time-i*.48));
            int w=new int[]{6,5,5,4,3,2}[i],h=new int[]{4,4,3,3,2,2}[i];
            r.put("caudal"+i,i%2==0?"flank":"jade",x,2,7.5+i*3,w,h,3);
            r.put("tailplate"+i,i%2==0?"brass":"aqua",x,2+h,7.5+i*3,w-1,1,2);
        }
        return List.copyOf(r.out);
    }

    /** +X, -X, +Y, -Y, +Z, -Z. Each face: origin, across, down, pixel UV.
     *  Across cross down points inward in the Y-up frame; MC inverts Y. */
    public static double[][] faces(Box b) {
        double x=b.x,y=b.y,z=b.z,u=b.u,v=b.v,w=b.w,h=b.h,d=b.d;
        return new double[][] {
            {x+w,y+h,z+d,0,0,-d,0,-h,0,u+w,v+d},
            {x,y+h,z,0,0,d,0,-h,0,u+2*w+d,v+d},
            {x,y+h,z,w,0,0,0,0,d,u,v},
            {x,y,z+d,w,0,0,0,0,-d,u+w,v},
            {x,y+h,z+d,w,0,0,0,-h,0,u+w+d,v+d},
            {x+w,y+h,z,-w,0,0,0,-h,0,u,v+d}
        };
    }
}
