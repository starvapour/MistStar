package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Ground-centred plant; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, droplet count, pose amplitudes and dimensions are artistic interpretations. */
public final class HollowGourdGeometry {
    private HollowGourdGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="hollow_gourd";
    public static final float SCALE=1.0f;
    public static final int CYCLE=108;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    // Vine joints on the physically supported undersurface. Index sets static handedness.
    // x, z, y relative to crown, lengths of upper and lower segments.
    private static final int[][] STEMS={
        {-15,-4,-9,12,11}, {-9,-10,-8,13,11}, {-1,-12,-8,9,11},
        {9,-9,-8,12,12}, {15,-2,-9,11,12}, {10,7,-8,14,10},
        {1,10,-7,10,10}, {-10,7,-7,11,12}
    };
    public static final int VINE_COUNT=STEMS.length;
    private static final class Builder {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String material,float x,float y,float z,int w,int h,int d) {
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;
                for(int j=q;j<=q+du;j++) t=Math.max(t,sky[j]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int k=u;k<=u+du;k++) sky[k]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,int x,int y,int z,int i){
            parts.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        // Five adjacent horizontal chords. Front and rear shoulders intentionally differ.
        void band(String m,int x,int z,int y,int h,int w,int d,int tip){
            int a=Math.round(.37f*d),b=Math.round(.74f*d);
            int[] cuts={-d,-b,-a,a,b,d};
            int[] widths={tip,w-2,w,w-3,tip+1};
            for(int k=0;k<5;k++){
                int r=widths[k];
                box(m,x-r+(k==1?1:0),y,z+cuts[k],2*r,h,cuts[k+1]-cuts[k]);
            }
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        // A high, asymmetric, closed canopy; no exposed interior or discharge aperture.
        a.band("husk", 0, 0,-17, 6,21,16,13);
        a.band("husk",-1, 0,-22, 5,20,15,12);
        a.band("husk", 0, 0,-11, 4,19,14,10);
        a.band("husk", 1, 0,-26, 4,16,13, 9);
        a.band("shade",0, 0, -7, 3,15,11, 8);
        a.band("husk", 4, 0,-30, 4,12,10, 7);
        a.band("calyx",0, 0, -4, 3,10, 8, 6);
        a.band("neck", 6,-1,-33, 3, 9, 7, 5);
        a.band("neck", 7,-1,-36, 3, 7, 5, 4);
        a.box("cup",  2,-38,-5,10,2,8);
        a.box("cup",  4,-39,-4, 6,1,6);
        // Upturned sepals cup the seed at the closed top.
        a.box("bract", 0,-39,-3,2,3,5);
        a.box("bract",-2,-40,-2,3,2,3);
        a.box("bract",12,-39,-4,2,3,6);
        a.box("bract",13,-40,-3,3,2,4);
        a.box("bract", 5,-39, 3,5,3,2);
        a.box("bract", 7,-40, 5,3,2,2);
        a.finish("crown","",0,-26,0,-1);

        // One continuous fluted stem: embedded in the base of the flexible body.
        a.box("foot",-5,-3,-5,10,3,10);
        a.box("stem",-4,-8,-4,8,5,8);
        a.box("stem",-3,-15,-3,6,7,6);
        a.box("stem",-2,-21,-3,5,6,5);
        a.box("stem",-3,-25,-3,6,4,6);
        a.box("bridge",-4,-29,-4,8,4,8);
        for(int s:new int[]{-1,1}){
            a.box("rib",s*4-1,-10.125f,-1,2,7,3);
            a.box("rib",s*3-1,-16,.25f,2,6,2);
            a.box("rib",s*2.6f-1,-23,-1.5f,2,7,2);
            a.box("foot",s*6.5f-1.5f,-3,-1,3,3,3);
            a.box("foot",s*9-1,-1,0,2,1,2);
            a.box("foot",s*2-2,-2,s*6.5f-1.5f,4,2,3);
            a.box("root",s*3-1,-1,s*9-1,2,1,2);
            a.box("strut",s*4-1,-27,-2,2,5,4);
            a.box("strut",s*6-2,-30,-2.5f,4,4,5);
        }
        a.finish("support","",0,0,0,-1);
        for(int i=0;i<STEMS.length;i++){
            var r=STEMS[i]; int m=r[3],n=r[4];
            a.box("joint",-1.5f,-1,-1.5f,3,4,3);
            a.box("vine",-1,3,-1,2,m-3,2);
            a.finish("vine"+i,"crown",r[0],r[2],r[1],i);
            a.box("knot",-1.12f,-1,-1.12f,2,3,2);
            a.box("thread",-.5f,2,-.5f,1,n-2,1);
            a.box("lip",-1,n-1,-1,2,2,2);
            a.finish("tip"+i,"vine"+i,0,m,0,i);
            a.box("nectar",-.5f,0,-.5f,1,2,1);
            a.box("bead",-1.5f,2,-1.5f,3,3,3);
            a.box("beadEnd",-1,5,-1,2,1,2);
            a.finish("drop"+i,"tip"+i,0,n+1,0,i);
        }
        // Folded seed points to -Z. Its bevels are solid and its release is externally posed.
        a.box("keel",-1,-1,-7,2,2,11);
        for(int side:new int[]{-1,1}) for(int j=0;j<3;j++) {
            int x=side>0?1+2*j:-3-2*j;
            a.box("sail",x,-1-j,-5+3*j,2,2,10-3*j);
        }
        a.box("grain",-1,1,-1,2,1,3);
        a.finish("seed","crown",7,-41,-1,-1);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float u){return Float.isFinite(u)?Math.min(1,Math.max(0,u)):0;}
    /** shock and release are externally driven single-shot progress in [0,1].
     * No gameplay, emissions, loot or seasonal trigger. sap=0 hides all droplets. */
    public static Pose pose(Section s,float age,float shock,float sap,boolean showSeed,float release){
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0; boolean show=true;
        double t=(Float.isFinite(age)?age%CYCLE:0)*(2*Math.PI/CYCLE);
        double hit=Math.sin(unit(shock)*4*Math.PI)*Math.pow(1-unit(shock),2);
        int i=s.index();
        if(s.id().equals("crown")){
            roll=(float)(.016*Math.sin(t)+.105*hit);pitch=(float)(.009*Math.cos(t)+.038*hit);
        } else if(s.id().startsWith("vine")){
            float dir=Math.signum(x);
            roll=(float)(-.091*dir+.048*Math.sin(t+.65*i)-.113*hit);
            pitch=(float)(.076*Math.signum(z)+.046*Math.cos(t+.7*i));
        } else if(s.id().startsWith("tip")){
            roll=(float)(.13*Math.signum(STEMS[i][0])+.058*Math.cos(t+.65*i)+.116*hit);
            pitch=(float)(-.068*Math.signum(STEMS[i][1])+.057*Math.sin(t+.57*i));
        } else if(s.id().startsWith("drop")){
            show=unit(sap)*VINE_COUNT>i;
        } else if(s.id().equals("seed")){
            show=showSeed;
            float f=unit(release);
            x+=16*f; y-=f*(16-13*f); z-=21*f;
            yaw=-.65f; pitch=f*(.30f-.44f*f); roll=.16f*f;
        }
        return new Pose(x,y,z,pitch,yaw,roll,show);
    }
}
