package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Original visual proposal. Model pixels, floor Y=24, looking down -Z.
 * All boxes are absolute at rest. Bones receive absolute translation offsets,
 * never accumulating motion. No game logic or resource loading.
 */
public final class SnowfieldFurballGeometry {
    private SnowfieldFurballGeometry() {}
    public static final int ATLAS = 256;
    public enum Bone { PUFF, BIB, CREST, FACE, EYES, LEFT, RIGHT, RUMP, LF, RH, RF, LH }
    public record Box(Bone bone, String coat, float x, float y, float z,
                      int w, int h, int d, int u, int v) {}
    public record Shift(float x, float y, float z) {}
    public static final List<Box> BOXES = build();

    private static final class Sheet {
        final List<Box> out = new ArrayList<>();
        int u=1,v=1,row;
        void box(Bone b,String coat,double cx,double y,double z,int w,int h,int d) {
            int span=2*(w+d);
            if(u+span>=ATLAS) {u=1;v+=row+2;row=0;}
            if(v+h+d>=ATLAS) throw new IllegalArgumentException("UV overflow");
            out.add(new Box(b,coat,(float)(cx-w/2.0),(float)y,(float)z,w,h,d,u,v));
            u+=span+2;row=Math.max(row,h+d);
        }
    }
    private static List<Box> build() {
        Sheet a=new Sheet();
        // A square bundle of stacked locks. No visible neck, ears or ball tail.
        a.box(Bone.PUFF,"wool",0,12.7,-4.4,12,9,11);
        a.box(Bone.PUFF,"belly",.08,18.65,-4.25,10,4,10);
        a.box(Bone.PUFF,"wool",0,11.55,-3.85,10,3,9);
        a.box(Bone.PUFF,"wool",-.2,10.85,-2.7,7,2,6);
        a.box(Bone.RUMP,"wool",0,13.84,5.6,10,7,2);
        a.box(Bone.RUMP,"tip",-.65,14.72,6.93,6,4,2);
        a.box(Bone.RUMP,"tip",1.5,16.84,7.08,5,2,1);
        a.box(Bone.RUMP,"cream",.35,18.13,6.5,6,3,2);
        a.box(Bone.BIB,"cream",0,17.9,-6.7,10,4,4);
        a.box(Bone.BIB,"cream",0,19.62,-7.15,6,3,3);
        a.box(Bone.BIB,"cream",.35,20.77,-7.53,3,2,2);
        a.box(Bone.FACE,"mask",-.05,13.86,-7.27,10,6,4);
        a.box(Bone.FACE,"wool",0,12.54,-6.65,9,2,4);
        a.box(Bone.FACE,"tip",0,13.53,-7.54,3,2,2);
        a.box(Bone.FACE,"cream",0,17.28,-8.14,5,3,2);
        a.box(Bone.FACE,"nose",0,17.37,-8.85,2,1,1);
        a.box(Bone.FACE,"lip",0,18.21,-8.25,1,1,1);
        for(int s:new int[]{-1,1}) {
            Bone side=s<0?Bone.LEFT:Bone.RIGHT;
            a.box(side,"wool",s*5.64,13.86,-3.1,3,7,8);
            a.box(side,"tip",s*6.7,15.19,-.9,2,4,6);
            a.box(side,"tip",s*6.29,17.36,2.46,2,3,4);
            a.box(side,"wool",s*5.33,14.68,-6.14,3,5,5);
            a.box(side,"cream",s*5.04,17.76,-6.92,3,3,4);
            a.box(side,"cream",s*4.48,19.35,-5.31,3,2,4);
            a.box(side,"tip",s*5.99,13.21,-1.03,1,2,4);
            a.box(Bone.FACE,"cream",s*3.54,17.94,-7.61,3,2,2);
            a.box(Bone.FACE,"peach",s*3.92,17.25,-7.49,2,1,1);
            a.box(Bone.FACE,"cream",s*1.23,18.02,-8.39,2,2,1);
            a.box(Bone.EYES,"eye",s*3.03,15.23,-7.68,2,2,1);
            a.box(Bone.FACE,"brow",s*3.04,14.41,-7.42,3,1,1);
            a.box(Bone.FACE,"squint",s*3.01,16.14,-7.51,2,1,1);
            for(int j=0;j<2;j++) {
                Bone foot=s<0?(j==0?Bone.LF:Bone.LH):(j==0?Bone.RF:Bone.RH);
                double x=s*(j==0?3.32:3.64), z=j==0?-5.56:2.9;
                a.box(foot,"leg",x,20.16,z,2,3,3);
                a.box(foot,"pad",x,22,z-.79,3,2,4);
                a.box(foot,"nail",x,22.82,z-1.07,2,1,1);
            }
        }
        // Asymmetric crest: a windward curl and two folded ridges.
        a.box(Bone.CREST,"wool",-.16,11.28,-5.36,6,2,5);
        a.box(Bone.CREST,"tip",.32,10.24,-4.21,4,2,4);
        a.box(Bone.CREST,"tip",1.77,9.39,-3.72,3,2,3);
        a.box(Bone.CREST,"cream",2.97,9.03,-3.54,2,1,2);
        a.box(Bone.CREST,"cream",-2.72,10.81,-3.99,2,2,3);
        return List.copyOf(a.out);
    }

    private static double unit(float f) { return Math.max(0,Math.min(1,f)); }
    /** cycle, breath: independent radians. drive, alert, blink: [0,1]. */
    public static Shift sample(Bone b,float cycle,float breath,float drive,float alert,float blink) {
        double gait=unit(drive), listen=unit(alert), pulse=Math.sin(breath);
        double swing=Math.sin(cycle)*gait;
        double rise=-.18*pulse-.28*gait*Math.sin(2*cycle)-.26*listen;
        double x=.18*swing,y=rise,z=0;
        switch (b) {
            case LF, RF, RH, LH -> {
                // Non-overlapping quarter-cycle lifts: at least three paws stay down.
                int slot=b.ordinal()-Bone.LF.ordinal();
                double t=cycle/(Math.PI*2)-slot*.25;
                t-=Math.floor(t);
                double along=t<.25?-Math.cos(t*4*Math.PI):Math.cos((t-.25)*Math.PI/.75);
                x=0; y=t<.25?-.68*gait*Math.pow(Math.sin(t*4*Math.PI),2):0;
                z=-1.14*gait*along;
            }
            case FACE, EYES -> {
                x+=.23*listen*Math.sin(breath*.5);y-=.43*listen;z-=.12*pulse+.19*listen;
                if(b==Bone.EYES) z+=.52*unit(blink);
            }
            case CREST -> {x+=.19*swing;y-=.16*listen;z+=.22*swing;}
            case BIB -> {y-=.07*pulse;z-=.09*pulse;}
            case LEFT, RIGHT -> {x+=(b==Bone.LEFT?-1:1)*(.11*pulse+.09*listen);y+=.11*swing;}
            case RUMP -> {x-=.37*swing;y+=.21*swing;z+=.07*pulse;}
            case PUFF -> {}
        }
        return new Shift((float)x,(float)y,(float)z);
    }
}
