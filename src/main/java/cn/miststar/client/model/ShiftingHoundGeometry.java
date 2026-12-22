package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** Xi · standing exhibit. Centres, +Y up, -Z forward; 16 model units per block. */
public final class ShiftingHoundGeometry {
    private ShiftingHoundGeometry() {}
    public static final int RES=256;
    public record Piece(String id,String surface,double x,double y,double z,int w,int h,int d,int u,int v){}
    private static final class Frame {
        List<Piece> pieces=new ArrayList<>();
        int u=1,v=1,row=0;
        void box(String id,String surface,double x,double y,double z,int w,int h,int d){
            int du=2*(w+d),dv=h+d;
            if(u+du>RES-1){u=1;v+=row+2;row=0;}
            if(v+dv>RES-1)throw new IllegalStateException("UV overflow");
            pieces.add(new Piece(id,surface,x,y,z,w,h,d,u,v));
            u+=du+2;row=max(row,dv);
        }
    }
    /** phase in cycles. Accent only depicts an alternate silent display, no world input. */
    public static List<Piece> pose(double phase,boolean accent){
        Frame b=new Frame();
        double t=2*PI*phase, lift=.37*sin(t), surge=.27*sin(t-.8);
        double pulse=accent?pow(max(0,sin(4*t)),4):0;
        b.box("ribcage","scale",0,12.7+lift,-4,8,8,10);
        b.box("brisket","pearl",0,10.35+lift,-7.7,6,5,4);
        b.box("loins","scale",0,13.4+surge,2.6,6,6,6);
        b.box("pelvis","scale",0,13.1+surge,7.6,7,7,6);
        b.box("mantle","ridge",0,16.6+lift,-5.8,6,2,6);
        b.box("spine","ridge",0,16.35+surge,.25,4,1,7);
        b.box("sacrum","ridge",0,16.4+surge,6.4,5,2,6);
        b.box("nape","scale",0,15.18+lift,-9.7,5,6,5);
        b.box("throat","pearl",0,13.4+lift,-11.45,4,4,4);
        double skull=16.62+.18*sin(t+.3)+.52*pulse;
        b.box("cranium","ridge",0,skull,-13.4,6,5,6);
        b.box("crown","ridge",0,skull+2.25,-13.35,4,1,4);
        b.box("bridge","scale",0,skull-.34,-17.45,4,3,4);
        b.box("mandible","pearl",0,skull-2.02,-17.62,2,1,6);
        b.box("rostrum","scale",0,skull-.72,-20.49,3,2,3);
        b.box("tip","onyx",0,skull-1,-22.08,2,2,1);
        for(int s:new int[]{-1,1}){
            String a=s<0?"left_":"right_";
            b.box(a+"eye","eye",s*2.84,skull+.17,-15.18,1,2,2);
            b.box(a+"brow","stripe",s*2.59,skull+1.39,-14.65,2,1,4);
            b.box(a+"jawline","stripe",s*2.725,skull-1.24,-13.42,1,1,4);
            for(int k=0;k<3;k++){
                double q=t-k*.85;
                b.box(a+"glide"+k,"glide",s*((k==2?3.22:4.05)+.17*sin(q)),14.5+.39*sin(q)-.23*k,
                      -5.55+3.84*k+.37*cos(q),2,3,5);
                b.box(a+"fleck"+k,"signal",s*((k==2?4.04:4.82)+.17*sin(q)+.24*pulse),
                      14.65+.39*sin(q)-.23*k+.18*pulse,-5.45+3.84*k+.37*cos(q),1,1,3);
            }
            double f=-6.8+s*1.16,h=7.55-s*1.04;
            b.box(a+"shoulder","scale",s*4.47,11.57+.30*sin(t+.43),f,3,7,5);
            b.box(a+"front_crook","glide",s*4.78,8.82+.19*sin(t),f+.93,3,5,3);
            b.box(a+"front_cannon","scale",s*4.91,5.08,f+.45,2,6,2);
            b.box(a+"front_wrist","stripe",s*4.99,2.68,f-.04,2,2,2);
            b.box(a+"front_tip","onyx",s*4.91,1,f-.48,1,2,1);
            b.box(a+"haunch","scale",s*3.92,12.28+.28*sin(t-.9),h,4,8,6);
            b.box(a+"hind_knee","glide",s*4.43,9.7+.16*sin(t-.75),h-1.75,3,5,4);
            b.box(a+"shin","scale",s*4.45,7.29,h-.42,3,3,4);
            b.box(a+"hock","glide",s*4.55,6,h+1.62,2,3,3);
            b.box(a+"hind_cannon","scale",s*4.58,3.66,h+1.26,2,4,2);
            b.box(a+"hind_tip","onyx",s*4.58,1,h+.79,1,2,1);
        }
        // 第911章有尾，渐细与摆动为推演
        int[] widths={5,4,3,3,2,2,1,1};
        double[] yy={13.7,12.7,11.3,9.92,8.8,8.16,8.04,8.28};
        for(int i=0;i<8;i++){
            int w=widths[i];
            b.box("tail"+i,i>=6?"stripe":"ridge",.042*(i+1)*(i+1)*sin(t-.1*i),
                  yy[i]+.16*sin(t-i*.2),11.02+2.54*i,w,w,3);
        }
        return List.copyOf(b.pieces);
    }
}
