package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Near-spherical cave animal centred at y=-11; nominal soft-body diameter 0.10 block; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class MirageBeastGeometry {
    private MirageBeastGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="mirage_beast";
    public static final float SCALE=.073f;
    public static final int CYCLE=42;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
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
    }
    private static List<Section> build(){
        var a=new Builder();
        a.finish("body","",0,-11,0,0);
        // Disjoint connected slabs, clipped by an oblate ellipse. Unexposed
        // adjacent faces are masked in the atlas to prevent doubled alpha.
        int[][] bands={
            {-11,2,5,6,1}, {-9,3,8,8,0}, {-6,3,10,9,0},
            {-3,3,11,10,-1}, {0,3,11,10,-1}, {3,3,10,9,-1},
            {6,2,8,8,0}, {8,2,6,6,0}, {10,1,3,4,0}
        };
        for(int[] row:bands){
            int y=row[0],h=row[1],r=row[2],d=row[3],z=row[4],x=y>=3?1:(y<=-9?-1:0);
            a.box("skin",x-r,y,z-d/2,2*r,h,d);
            int outset=Math.max(1,d*3/10);
            a.box("skin",x-r+1,y,z-d/2-outset,2*r-2,h,outset);
            a.box("skin",x-r+1,y,z-d/2+d,2*r-2,h,outset);
            if(r>3)a.box("skin",x-r+3,y,z-d/2-outset-2,2*r-6,h,2);
            if(r>3)a.box("skin",x-r+3,y,z-d/2+d+outset,2*r-6,h,2);
        }
        a.finish("skin","body",0,0,0,0);
        // Uneven luminous organelles, not glands with fixed anatomical count.
        a.box("cell",-5.3f,-3.6f,-4.3f,2,2,3);
        a.box("cell",-3.6f,-3.3f,-3.8f,2,1,2);
        a.box("cell",-.65f,-5.6f,2.25f,2,1,3);
        a.box("cell",3.2f,-.7f,-1.95f,3,1,2);
        a.box("cell",4.95f,.35f,-1.5f,2,2,2);
        a.box("cell",-3.7f,3.3f,2.9f,3,2,2);
        a.box("cell",1.4f,4.2f,-5.3f,1,2,2);
        a.box("cell",1.3f,1.85f,4.7f,2,1,2);
        a.box("cell",-5.4f,1.95f,1.7f,1,1,1);
        a.finish("cells","body",0,0,0,0);
        // Small opt-in visual water streak. This implements no spawn or force.
        a.box("jet",.1f,.05f,0,1,1,3);
        a.box("jet",-.1f,.12f,3.3f,1,1,2);
        a.box("jet",.3f,.5f,5.7f,1,1,1);
        a.finish("jet","body",1,2,10,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    /** A visual pulse, not locomotion. Age in ticks, pulse in [0,1]. */
    public static Pose pose(Section s,float age,float pulse,boolean showJet){
        float a=Math.max(0,Math.min(1,pulse));
        float t=(float)(age*2*Math.PI/CYCLE);
        float phase=(float)Math.sin(t);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        boolean show=true;
        switch(s.id){
            case "body" -> {
                y+=.15f*phase;
                z-=a*.73f*Math.max(0,phase);
                rx=.065f*a*phase;
                rz=.057f*(float)Math.sin(t*.5f);
            }
            case "jet" -> {
                show=showJet&&a*phase>.48f;
                z+=phase*.25f;
            }
        }
        return new Pose(x,y,z,rx,ry,rz,show);
    }
}
