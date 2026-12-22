package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Continuous body. Y down, 21 overlapping, independently shaded cross-sections. */
public final class AbyssalNeedleSwimmerGeometry {
    private AbyssalNeedleSwimmerGeometry() {}
    public static final String ID = "abyssal_needle_swimmer";
    public static final int ATLAS = 256;
    public static final float SCALE = 16*.133f/42.74f;
    public record Box(int u,int v,float x,float y,float z,int w,int h,int d,float insetX,float insetY,float insetZ) {}
    public static final List<Box> BODY = body();

    private static List<Box> body() {
        var boxes=new ArrayList<Box>();
        // Successive cross-sections are part of one body, not an extension or appendage.
        // Rounded-width end sections stop at finite thickness on both ends.
        float[] wx={.84f,1.05f,1.38f,1.80f,2.24f,2.69f,3.08f,3.32f,3.46f,3.52f,
            3.49f,3.35f,3.16f,2.91f,2.54f,2.13f,1.79f,1.54f,1.27f,1.02f,.89f};
        float[] wy={.73f,.89f,1.10f,1.39f,1.73f,2.04f,2.33f,2.56f,2.69f,2.72f,
            2.68f,2.60f,2.45f,2.29f,2.07f,1.75f,1.47f,1.23f,1.04f,.85f,.74f};
        int u=2,v=2;
        for(int i=0;i<wx.length;i++){
            float t=(i+.5f)/wx.length;
            float cx=.64f*(float)Math.sin(t*5.5-.9)-.12f, cy=-.19f*(float)Math.cos(t*4-.6);
            // Sharpen the fine ends, leaving enough overlap even at the two narrowest joins.
            float taper=1-.16f*(float)Math.pow(2*t-1,4);
            float z=-21f+i*2f;
            boxes.add(new Box(u,v,cx-2,cy-2,z-.5f,4,4,3,(4-wx[i]*taper)*.5f,(4-wy[i]*taper)*.5f,.13f));
            u+=16;if(u>240){u=2;v+=10;}
        }
        return List.copyOf(boxes);
    }
}
