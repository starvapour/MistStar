package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Art-only freshwater bivalve. Rest plane y=0; local -Y up and -Z forward. */
public final class WhitestoneClamGeometry {
    private WhitestoneClamGeometry() {}
    public static final String ID = "whitestone_clam";
    public static final int ATLAS = 256;
    public static final float SCALE = .021f;
    public static final float HINGE_Y = -4.48f, HINGE_Z = 9.52f;
    public static final float MAX_OPEN_RADIANS = .83f;
    public record Box(String material, int u, int v, float x, float y, float z, int w, int h, int d) {}
    public record Section(String id, String parent, float x, float y, float z, List<Box> boxes) {}
    public record Pose(float x, float y, float z, float pitch, float yaw, float roll, boolean visible) {}

    private static final class Builder {
        final List<Section> sections = new ArrayList<>();
        final List<Box> boxes = new ArrayList<>();
        final int[] sky = new int[ATLAS];

        void cube(String m, float x, float y, float z, int w, int h, int d) {
            int du=2*(w+d), dv=h+d, u=-1, v=ATLAS;
            for (int q=1;q+du<ATLAS;q++) {
                int t=1;
                for (int k=q;k<=q+du;k++) t=Math.max(t,sky[k]);
                if (t<v) { u=q; v=t; }
            }
            if (u<0 || v+dv>=ATLAS) throw new IllegalStateException("UV overflow");
            for (int k=u;k<=u+du;k++) sky[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }

        /** Short rows rather than whole rectangular slabs: worn asymmetrical oval. */
        void valve(String material,float y,float back,float depthScale,float widthScale,boolean cap) {
            int[] left  = {-5,-8,-10,-11,-12,-12,-11,-11,-10,-8,-6};
            int[] right = { 5, 8, 10, 11, 11, 12, 12, 11, 10, 9, 6};
            var rows=new ArrayList<int[]>();
            for (int i=0;i<left.length;i++) {
                int l=Math.round(left[i]*widthScale), r=Math.round(right[i]*widthScale);
                int a=Math.round((i-6)*2*depthScale);
                int b=Math.round((i-5)*2*depthScale);
                if (b>a) rows.add(new int[]{l,r,a,b});
            }
            for (int i=0;i<rows.size();i++) {
                int[] row=rows.get(i);
                int end=row[3];
                while (i+1<rows.size() && rows.get(i+1)[0]==row[0] && rows.get(i+1)[1]==row[1] && rows.get(i+1)[2]==end)
                    end=rows.get(++i)[3];
                float offset=y*.006f; // Keep recessed tiers from sharing coincident side planes.
                cube(material, row[0]+offset, y, row[2]+back+offset-(cap?HINGE_Z:0), row[1]-row[0], 1, end-row[2]);
            }
        }

        void finish(String id,String parent,float x,float y,float z) {
            sections.add(new Section(id,parent,x,y,z,List.copyOf(boxes)));
            boxes.clear();
        }
    }

    private static List<Section> build() {
        var a=new Builder();
        a.finish("root_anchor","",0,0,0);

        a.valve("lower_hull",-1f,.70f,.65f,.71f,false);
        a.valve("lower_hull",-1.86f,.54f,.80f,.83f,false);
        a.valve("lower_hull",-2.75f,.25f,.91f,.93f,false);
        a.valve("lower_hull",-3.66f,0,1f,.99f,false);
        a.valve("lower_lip",-4.46f,0,1f,1f,false);
        a.finish("lower_valve","root_anchor",0,0,0);

        a.valve("upper_lip",-1f,0,1f,1f,true);
        a.valve("upper_hull",-1.91f,.18f,.95f,.97f,true);
        a.valve("upper_hull",-2.84f,.46f,.88f,.88f,true);
        a.valve("upper_hull",-3.76f,.73f,.77f,.80f,true);
        a.valve("upper_hull",-4.48f,1.12f,.65f,.67f,true);
        a.valve("upper_hull",-5.22f,1.55f,.50f,.51f,true);
        a.valve("upper_hull",-5.92f,1.93f,.29f,.32f,true);
        a.finish("upper_valve","root_anchor",0,HINGE_Y,HINGE_Z);

        a.cube("ligament",-3.6f,-.95f,-.55f,7,2,2);
        a.cube("ligament",-4.0f,-.25f,-1.65f,8,1,2);
        a.finish("hinge","root_anchor",0,HINGE_Y,HINGE_Z);

        // Fixed to lower valve; glimpsed only by opening. It never pops out.
        int[] left = {-2,-4,-6,-7,-7,-6,-4,-3};
        int[] right={ 2, 4, 6, 7, 7, 6, 5, 3};
        for (int i=0;i<left.length;i++) {
            float x=left[i]-.35f, z=-7.0f+1.7f*i;
            a.cube("mantle",x,-.44f,z,right[i]-left[i],1,2);
        }
        a.cube("tissue",-3.20f,-.89f,-5.6f,6,1,2);
        a.cube("tissue",-4.65f,-1.06f,-3.9f,10,1,2);
        a.cube("tissue",-4.82f,-1.13f,-2.25f,10,1,2);
        a.cube("tissue",-3.8f,-1.18f,-.36f,10,1,2);
        a.cube("tissue",-3.7f,-1.09f,1.43f,9,1,2);
        a.cube("tissue",-3.30f,-.91f,3.25f,6,1,2);
        a.cube("tissue",-1.88f,-1.46f,-3.0f,5,1,2);
        a.cube("tissue",-2.79f,-1.57f,-1.45f,7,1,2);
        a.cube("tissue",-2.42f,-1.46f,.35f,5,1,2);
        a.cube("tissue",-1.88f,-1.32f,2.1f,3,1,2);
        a.cube("muscle",-4.61f,-1.05f,-3.04f,2,1,3);
        a.cube("muscle",2.65f,-.86f,3.04f,2,1,2);
        a.finish("soft_body","lower_valve",0,-3.52f,0);

        return List.copyOf(a.sections);
    }

    public static final List<Section> SECTIONS=build();

    /** 0=closed, 1=open visual pose only. No behavior, torque, condition, or timer. */
    public static Pose pose(Section s,float openness) {
        float t=Float.isFinite(openness)?Math.clamp(openness,0f,1f):0f;
        t=t*t*(3f-2f*t);
        return new Pose(s.x(),s.y(),s.z(),"upper_valve".equals(s.id())?-MAX_OPEN_RADIANS*t:0f,0f,0f,true);
    }
}
