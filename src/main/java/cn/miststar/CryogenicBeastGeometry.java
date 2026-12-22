package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Miststar #26. Local coordinates in blocks: Y up, -Z front, origin on the substrate. */
public final class CryogenicBeastGeometry {
    private CryogenicBeastGeometry() {}
    public static final int WIDTH=512, HEIGHT=256, PERIOD_TICKS=480;
    public record Face(int a,int b,int c,int d,int nx,int ny,int nz,int u,int v,int w,int h) {}
    public record Part(int slice,String material,int x,int y,int z,int w,int h,int d,List<Face> faces) {}
    public record Box(Part part,float x0,float y0,float z0,float x1,float y1,float z1) {
        public float x(int k){return (k&1)==0?x0:x1;}
        public float y(int k){return (k&2)==0?y0:y1;}
        public float z(int k){return (k&4)==0?z0:z1;}
    }
    private static final int[] Z={-28,-26,-23,-19,-15,-10,-5,0,5,10,15,19,23,26,28};
    private static final int[] R={  8, 11, 13, 14, 15, 16,16,16,16,15,14,12,10,7};
    private static final int[] H={ 16, 19, 21, 23, 25, 26,26,26,25,24,22,19,16,11};
    private static final class Sculpt {
        final ArrayList<Part> parts=new ArrayList<>();
        int u,v,row;
        void add(int i,String mat,int x,int y,int w,int h) {
            int d=Z[i+1]-Z[i];
            int span=2*(w+d)+2;
            if(u+span>WIDTH){v+=row;row=u=0;}
            if(v+h+d+2>HEIGHT)throw new IllegalStateException("UV atlas overflow");
            int s=u+1,t=v+1;
            List<Face> faces=List.of(
                new Face(3,1,0,2,0,0,-1,s,t+d,w,h),
                new Face(2,0,4,6,-1,0,0,s+w,t+d,d,h),
                new Face(6,4,5,7,0,0,1,s+w+d,t+d,w,h),
                new Face(7,5,1,3,1,0,0,s+2*w+d,t+d,d,h),
                new Face(2,6,7,3,0,1,0,s,t,w,d),
                new Face(4,0,1,5,0,-1,0,s+w,t,w,d));
            parts.add(new Part(i,mat,x,y,Z[i],w,h,d,faces));
            row=Math.max(row,h+d+2); u+=span;
        }
        List<Part> make(){
            for(int i=0;i<R.length;i++) {
                int r=R[i],h=H[i];
                if(i<3) {
                    // Three real open cross sections. The separate animal on its back is NOT geometry.
                    int gap=6-i, low=4+i, high=14-i;
                    add(i,"jaw",1-r,low-3,2*r-2,3);
                    for(int sign:new int[]{-1,1}) {
                        add(i,"ruff",sign<0?-r:gap,low,r-gap,high-low);
                        add(i,"locks",sign<0?-r-1:r,low+1,1,high-low-2);
                    }
                    add(i,"brow",-r+1,high,2*r-2,h-high);
                    if(i==0){
                        add(i,"locks",-6,11,1,3);
                        add(i,"locks",-5,13,2,1);
                        add(i,"locks",-2,13,3,1);
                        add(i,"locks",3,12,2,2);
                        add(i,"locks",5,10,1,4);
                        add(i,"mantle",-5,16,8,1);
                    }
                    if(i>0)add(i,"belly",2-r,0,2*r-4,low-3);
                } else {
                    add(i,"belly",2-r,0,2*r-4,3);
                    add(i,"skirt",1-r,3,2*r-2,4);
                    if(i==3) {
                        add(i,"fur",-r,7,r-4,h-12);
                        add(i,"recess",-4,7,8,h-12);
                        add(i,"fur",4,7,r-4,h-12);
                    } else add(i,"fur",-r,7,2*r,h-12>0?h-12:1);
                    if(i==13) {
                        add(i,"mantle",2-r,8,2*r-4,3);
                        continue;
                    }
                    add(i,"mantle",2-r,h-5,2*r-4,3);
                    add(i,"crown",5-r,h-2,2*r-10,2);
                    for(int side=0;side<2;side++) {
                        int edge=side==0?-r: r-2;
                        add(i,"ruff",edge,h-5,2,1+(i*7+side*2)%3);
                        int tip=2+(i*7+side*3)%5;
                        add(i,"locks",side==0?-r-1:r,tip,1,h-6-tip);
                        if((i+side)%3!=2 && h-10-tip>0)
                            add(i,"locks",side==0?-r-2:r+1,tip+2,1,h-10-tip);
                    }
                    // Unlit segmented ribbons, three separate profiles. No flags, ears or eyes.
                    if(i>=4 && i<=10) {
                        int w=i==4||i==10?2:4;
                        add(i,"sensor",-w/2,h,w,1);
                    }
                    if(i>=5 && i<=9) {
                        int w=i==5||i==9?2:3;
                        add(i,"sensor",-7,h,w,1);
                        add(i,"sensor",7-w,h,w,1);
                    }
                }
            }
            return List.copyOf(parts);
        }
    }
    public static final List<Part> PARTS=new Sculpt().make();
    private static final double K=2*Math.PI/56;
    private static float plane(int z,double p){return (float)((z+1.45*Math.sin(p-K*z))/8);}
    /** Actor displacement is left to the caller. Clock advances only a slow contraction wave. */
    public static List<Box> pose(double ticks) {
        double p=(ticks%PERIOD_TICKS)*2*Math.PI/PERIOD_TICKS;
        ArrayList<Box> out=new ArrayList<>(PARTS.size());
        int last=-1;
        float sx=0,sy=0,z0=0,z1=0;
        for(Part a:PARTS){
            if(last!=a.slice){
                last=a.slice;
                double tension=Math.cos(p-K*(a.z+a.d*.5));
                sx=(float)((1+.035*tension)/8);
                sy=(float)((1+.053*tension)/8);
                z0=plane(a.z,p); z1=plane(a.z+a.d,p);
            }
            out.add(new Box(a,a.x*sx,a.y*sy,z0,(a.x+a.w)*sx,(a.y+a.h)*sy,z1));
        }
        return out;
    }

    // 由面洞沿外唇爬向背中线，停留时足底随第七段感知带起伏
    static double[] seat(double age,int tick) {
        double p=age*2*Math.PI/PERIOD_TICKS;
        double lip=-plane(-28,p),rest=-.5*(plane(-5,p)+plane(0,p));
        double h0=5*(1+.053*Math.cos(p-K*(-24.5)))/8;
        double h1=27*(1+.053*Math.cos(p-K*(-2.5)))/8;
        if (tick<9) return new double[]{lip-.38,h0};
        if (tick<15) return new double[]{lip-.38+(tick-9)*.13,h0};
        if (tick<28) return new double[]{lip+.4,h0+(tick-15)*(2.6-h0)/13};
        if (tick<40) return new double[]{lip+.4-(tick-28)*.12,2.6+(tick-28)*.048};
        if (tick<56) return new double[]{lip-1.04+(rest-lip+1.04)*(tick-40)/16,3.176+(h1-3.176)*(tick-40)/16};
        return new double[]{rest,h1};
    }

}
