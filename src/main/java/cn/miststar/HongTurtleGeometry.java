package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Standalone Java 21. Y down; nose points toward -Z. Measurements are design choices. */
public final class HongTurtleGeometry {
    private HongTurtleGeometry() {}
    public static final int ATLAS = 256;
    public static final float SCALE = .59375f, SIDE_SCALE=.54f;
    public static final String ID = "hong_turtle";
    public record Box(String material, int u, int v, float x, float y, float z, int w, int h, int d) {}
    public record Section(String id, float x, float y, float z, int side, List<Box> boxes) {}
    public record Pose(float pitch, float yaw, float roll) {}

    // 5 blind pits: the closed floor is part of the carapace, never an aperture.
    // x,z, radius along x,z; modeled in integer pixels down from a continuous plateau.
    private static final int[][] PITS={{-7,-8,3,3},{7,-8,3,3},{0,0,4,3},{-7,8,3,3},{7,8,3,3}};
    private static int elevation(int x,int z) {
        double X=x+.5,Z=z+.5;
        double ax=2*Math.floor(X/2)+1,az=2*Math.floor(Z/2)+1;
        double r=Math.sqrt(ax*ax/289+az*az/400);
        if(r>1.0) return 0;
        int tier= r>.93?2:r>.84?4:r>.73?6:8;
        for(int[] p:PITS) {
            double a=(X-p[0])/p[2],b=(Z-p[1])/p[3];
            double q=a*a+b*b;
            if(q<.48) return 5;
            if(q<1.0) return 7;
        }
        return tier;
    }
    private static final class Atlas {
        final int[] skyline = new int[ATLAS];
        void add(List<Box> g,String material,float x,float y,float z,int w,int h,int d) {
            int bw=2*(w+d),bh=d+h;
            int u=1,v=ATLAS;
            for(int q=1;q+bw<ATLAS;q++) {
                int top=1;
                for(int j=q;j<=q+bw;j++)top=Math.max(top,skyline[j]);
                if(top<v){u=q;v=top;}
            }
            if(v+bh>=ATLAS) throw new IllegalStateException("Atlas overflow");
            g.add(new Box(material,u,v,x,y,z,w,h,d));
            for(int k=u;k<=u+bw;k++)skyline[k]=v+bh+1;
        }
    }
    private static Section body(Atlas a) {
        var g=new ArrayList<Box>();
        int[][] map=new int[40][34];
        for(int z=0;z<40;z++) for(int x=0;x<34;x++)map[z][x]=elevation(x-17,z-20);
        // Non-overlapping cuboids from the same base; no separate floating rim geometry.
        for(int z=0;z<40;z++)for(int x=0;x<34;x++){
            int e=map[z][x];if(e==0) continue;
            int w=1,d=1;
            while(x+w<34 && map[z][x+w]==e)w++;
            grow:while(z+d<40){
                for(int k=0;k<w;k++) if(map[z+d][x+k]!=e)break grow;
                d++;
            }
            for(int j=0;j<d;j++)for(int k=0;k<w;k++)map[z+j][x+k]=0;
            a.add(g,"shell",x-17,-e,z-20,w,e,d);
        }
        int[] rim={8,12,15,17,15,12,8};
        int[] cuts={-20,-16,-12,-8,8,12,16,20};
        for(int z=0;z<rim.length;z++){
            int w=rim[z];
            a.add(g,"rim",-w,0,cuts[z],2*w,2,cuts[z+1]-cuts[z]);
            int b=w-3;
            a.add(g,"base",-b,2,cuts[z],2*b,3,cuts[z+1]-cuts[z]);
        }
        a.add(g,"belly",-10,5,-13,20,2,26);
        return new Section("shell",0,0,0,0,List.copyOf(g));
    }
    private static Section head(Atlas a){
        var g=new ArrayList<Box>();
        a.add(g,"neck",-4,-2,-6,8,6,9);
        a.add(g,"cheek",-6,-4,-14,12,8,8);
        a.add(g,"brow",-5,-5,-14,10,1,7);
        a.add(g,"face",-5,-3,-17,10,6,3);
        a.add(g,"nose",-4,-2,-18,8,4,1);
        a.add(g,"jaw",-4,3,-16,8,1,2);
        for(int s:new int[]{-1,1}){
            a.add(g,"eye",s*5.2f-1,-3,-15.35f,2,3,2);
            a.add(g,"crest",s*5.17f-1,-4.05f,-15,2,1,3);
        }
        return new Section("head",0,2,-16,0,List.copyOf(g));
    }
    private static Section limb(Atlas a,int side,boolean front){
        var g=new ArrayList<Box>();
        int dz=front?-1:1;
        // Canvas coordinates for the left limb; reflect about the longitudinal midline.
        int[][] steps={{-3,-2,-3,9,6,7},{4,0,-2,6,6,6},{8,3,-2,5,4,7},{11,4,-1,4,3,6}};
        for(int k=0;k<steps.length;k++){
            int[] b=steps[k];
            int x=b[0],z=b[2]+k,w=b[3],d=b[5];
            if(!front && k>=2) {x--;w--;}
            a.add(g,k<2?"limb":"paw",side>0?x:-x-w,b[1]-(k==2?.20f:0),dz>0?z:-z-d,w,b[4],d);
        }
        for(int i=0;i<3;i++) {
            int x=front?15:13,z=2+i*2;
            a.add(g,"nail",side>0?x:-x-1,5.3f,dz>0?z:-z-1,1,1,1);
        }
        return new Section((front?"fore_":"hind_")+(side>0?"left":"right"),
                side*10,4,front?-10:10,side,List.copyOf(g));
    }
    private static List<Section> build(){
        var a=new Atlas();var g=new ArrayList<Section>();
        g.add(body(a));g.add(head(a));
        var tail=new ArrayList<Box>();
        a.add(tail,"tail",-2,-1,-2,4,3,6);
        a.add(tail,"tail",-1,0,4,2,2,3);
        g.add(new Section("tail",0,3,17,0,List.copyOf(tail)));
        for(int side:new int[]{1,-1}) {
            g.add(limb(a,side,true));g.add(limb(a,side,false));
        }
        return List.copyOf(g);
    }
    public static final List<Section> SECTIONS=build();

    /** Ticks are continuous animation time; swim is a pose blend, not simulated AI. */
    public static Pose pose(Section s,float ageInTicks,float swim,float stride,float speed) {
        double t=ageInTicks*(Math.PI*2/56), f=Math.max(0,Math.min(1,swim));
        if(s.id.equals("shell"))return new Pose(0,0,0);
        if(s.id.equals("head"))return new Pose((float)(.035*Math.sin(t)+.08*f), (float)(.04*Math.cos(t)),0);
        if(s.id.equals("tail"))return new Pose(0,(float)(.12*f*Math.sin(t)),0);
        double p=t+(s.id.startsWith("fore_")?0:Math.PI);
        double swing=stride+(s.id.startsWith("fore_")== (s.side>0)?0:Math.PI);
        double gait=(1-f)*Math.max(0,Math.min(speed,1));
        double plant=.12*gait*Math.cos(swing);
        double lift=.055*gait*Math.max(0,Math.sin(swing));
        return new Pose((float)(f*.09*Math.cos(p)),(float)(s.side*(f*.30*Math.sin(p)+plant)),
                (float)(s.side*(f*(-.19+.105*Math.cos(p))-lift)));
    }
}
