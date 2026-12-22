package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Shared, client-independent model data. +Y down, -Z forward; coordinates in model pixels. */
public final class DrumwingGeometry {
    private DrumwingGeometry() {}
    public static final int ATLAS = 256;
    public static final float SCALE = 0.14f; // art direction, not a measured size
    public static final String ID = "drumwing_butterfly";
    public record Box(String material, int u, int v, float x, float y, float z, int w, int h, int d) {}
    public record Section(String id, float x, float y, float z, int side, List<Box> boxes) {}
    public record Motion(float xRot, float yRot, float zRot) {}

    // Each line: leading edge to trailing edge. The opening at the bottom is deliberate.
    // A common apex and a contour-dependent radius keep the cupped wing conical in 3D.
    private static final int[][] OUTLINE = {
        {0,-2}, {4,-5}, {11,-11}, {18,-14}, {22,-14}, {24,-12}, {23,-7},
        {21,-1}, {18,3}, {17,6}, {16,8}, {12,11}, {10,11}, {7,9}, {3,4}, {0,2}
    };
    static double radius(double x, double z) {
        final double cx=11.5, cz=-2.5, dx=x-cx, dz=z-cz;
        double first=Double.POSITIVE_INFINITY;
        for (int i=0; i<OUTLINE.length; i++) {
            int[] a=OUTLINE[i], b=OUTLINE[(i+1)%OUTLINE.length];
            double ex=b[0]-a[0], ez=b[1]-a[1], div=dx*ez-dz*ex;
            if (Math.abs(div)<1e-10) continue;
            double ax=a[0]-cx, az=a[1]-cz;
            double t=(ax*ez-az*ex)/div, s=(ax*dz-az*dx)/div;
            if (t>0 && s>=-1e-9 && s<=1+1e-9) first=Math.min(first,t);
        }
        return 1/first;
    }
    private static int tier(int x, int z) {
        double r=radius(x+0.5,z+0.5);
        return r>1.000001 ? -1 : (int)Math.round(7*(1-r));
    }
    // Sequential vanilla box UV islands with a one-pixel gap on each side.
    private static final class Atlas {
        int u=1,v=1,next=1;
        void box(List<Box> group,String mat,float x,float y,float z,int w,int h,int d) {
            int bw=2*(w+d),bh=d+h;
            if (u+bw>=ATLAS) {u=1;v=next;}
            if (v+bh>=ATLAS) throw new IllegalStateException("Drumwing atlas overflow");
            group.add(new Box(mat,u,v,x,y,z,w,h,d));
            next=Math.max(next,v+bh+2); u+=bw+2;
        }
    }
    private static Section wing(int side, Atlas atlas) {
        var boxes=new ArrayList<Box>();
        int[][] cells=new int[25][24];
        for (int z=0;z<25;z++) for (int x=0;x<24;x++) cells[z][x]=tier(x,z-14);
        // Greedy rectangles within each terrace; never bridge two different heights.
        for (int z=0;z<25;z++) for (int x=0;x<24;x++) {
            int t=cells[z][x];
            if (t<0) continue;
            int w=1,d=1;
            while (x+w<24 && cells[z][x+w]==t) w++;
            depth: while (z+d<25) {
                for (int j=0;j<w;j++) if (cells[z+d][x+j]!=t) break depth;
                d++;
            }
            for (int k=0;k<d;k++) for (int j=0;j<w;j++) cells[z+k][x+j]=-1;
            atlas.box(boxes,"wing",side==1 ? x : -x-w,-t-1,z-14,w,2,d);
        }
        return new Section(side==1 ? "left_wing" : "right_wing", side*2.0f,-0.45f,-2.0f,side,List.copyOf(boxes));
    }
    private static List<Section> make() {
        Atlas a=new Atlas();
        var body=new ArrayList<Box>();
        a.box(body,"thorax",-2.5f,-2,-5,5,4,7);
        a.box(body,"crest",-1.5f,-2.35f,-4.5f,3,1,5);
        a.box(body,"head",-2,-1.85f,-8,4,4,3);
        a.box(body,"abdomen",-1.5f,-1.4f,2,3,3,5);
        a.box(body,"tail",-1,-.9f,7,2,2,4);
        a.box(body,"tip",-.5f,-.45f,11,1,1,2);
        for (int s:new int[]{-1,1}) {
            a.box(body,"eye",s*1.8f-1,-1.45f,-8.4f,2,2,2);
            for (int i=0;i<3;i++) {
                a.box(body,"feeler",s*(1.23f+i*0.95f)-.5f,-2.2f-i*.9f,-9-i*1.9f,1,1,2);
                a.box(body,"leg",s*1.5f-.5f,1.8f,-4+i*2.25f,1,2,1);
                a.box(body,"leg",s*1.5f-.5f,3.75f,-4+i*2.25f,1,1,2);
            }
            a.box(body,"tip",s*3.95f-.5f,-4.2f,-13.6f,1,1,1);
        }
        return List.of(new Section("body",0,0,0,0,List.copyOf(body)),wing(1,a),wing(-1,a));
    }
    public static final List<Section> SECTIONS=make();

    /** Independent span-wise twist and mirrored lift. Input is continuous animation time in ticks. */
    public static Motion motion(int side, float ageInTicks) {
        if (side==0) return new Motion(0,0,0);
        if (side!=1 && side!=-1) throw new IllegalArgumentException("wing side");
        double phase=ageInTicks*(2*Math.PI/5.5);
        float lift=(float)(.27+.56*Math.sin(phase));
        float twist=(float)(.24*Math.cos(phase));
        float sweep=(float)(.08*Math.sin(phase+.68));
        return new Motion(twist,side*sweep,-side*lift);
    }
}
