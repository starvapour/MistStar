package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** A flexible, footless mat. Local +Y is down and -Z is the leading end. */
public final class MossCrawlerGeometry {
    private MossCrawlerGeometry() {}
    public static final String ID = "moss_crawler";
    public static final int ATLAS = 256, CYCLE = 192;
    public static final float SCALE = 1.0f;
    public record Box(String material, int u, int v, float x, float y, float z, int w, int h, int d) {}
    public record Section(String id, String parent, float x, float y, float z, int index, List<Box> boxes) {}
    public record Pose(float x, float y, float z, float pitch, float yaw, float roll) {}

    // Profile: pivot X and Z, main width, top height. Fringes deliberately break the profile.
    private static final int[][] PROFILE = {
        { 1,-23,23,5}, {-2,-14,34,6}, {-2,-5,42,8}, {2,5,36,8}, {4,15,31,7}, {-1,24,20,5}
    };

    private static final class Builder {
        final List<Section> parts = new ArrayList<>();
        final List<Box> boxes = new ArrayList<>();
        final int[] skyline = new int[ATLAS];
        int shoots = PROFILE.length;
        void box(String material, float x, float y, float z, int w, int h, int d) {
            int du = 2*(w+d), dv = h+d, u = -1, v = ATLAS;
            for (int left = 1; left+du < ATLAS; left++) {
                int top = 1;
                for (int j=left; j<=left+du; j++) top = Math.max(top,skyline[j]);
                if(top<v) {u=left; v=top;}
            }
            if (u<0 || v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for (int j=u; j<=u+du; j++) skyline[j]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void pad(float x, float y, float z, int w, int d, String tone) {
            // Dense low cushions, with the raised part offset rather than a square cut.
            box(tone,x-w*.5f,y-1.55f,z-d*.5f,w,2,d);
            if (w>=4 && d>=3)
                box(tone,x-(w-2)*.5f+.25f,y-2.5f,z-(d-1)*.5f-.18f,w-2,1,d-1);
        }
        void blade(float x, float y, float z, int shaft, int lean, int zlean, String tone) {
            // Solid 1px thickness, overlapping tapered steps. No detached leaf islands.
            box(tone,x,y-shaft,z,2,shaft,1);
            box(tone,x+.75f*lean+.15f,y-shaft-1.82f,z+.34f*zlean,1,2,1);
            if(shaft>=4)
                box(tone,x+1.05f*lean+.17f,y-shaft-2.66f,z+.67f*zlean,1,1,1);
        }
        void tuft(float x, float y, float z, int height, int bias, int parent) {
            blade(0,0,0,height,bias,1,"reed");
            blade(-1.25f,-.1f,.79f,Math.max(2,height-2),-1,1,"blade");
            blade(1.15f,.29f,-1.11f,Math.max(2,height-1),1,-1,"blade");
            int i=shoots++;
            parts.add(new Section("sprig"+i,"mat"+parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        void finish(int i, int x, int z) {
            parts.add(new Section("mat"+i,"",x,0,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }

    private static List<Section> build() {
        var a = new Builder();
        for(int i=0;i<PROFILE.length;i++){
            int cx=PROFILE[i][0], cz=PROFILE[i][1], w=PROFILE[i][2], h=PROFILE[i][3];
            float l=-w/2f;
            float top=-h-.105f*i;
            float begin=(i==0?-4.83f:-7.17f)+i*.033f;
            int depth=i==0||i==5?12:14;
            a.box("sod",l,top,begin,w,h,depth);
            // Joined dark, low fringe. No isolated legs or feet. Front and back each soften to a shallow rim.
            a.box("edge",l-2.08f,-4.88f+i*.065f,begin+1.25f,4,4,depth-4);
            a.box("edge",w*.5f-1.88f,-4.23f+i*.075f,begin+3.3f,4,3,depth-4);
            a.box("felt",l+2.32f,top-1.12f,begin-.57f,w-6,2,depth-3);
            a.box("frond",l-1.18f,top-.22f,begin+1.85f,5,2,depth-7);
            a.box("frond",w*.5f-5.11f,top+.36f,begin+6.08f,6,2,depth-7);
            // Dark moss cushions and pale tufted grass form distinct patches, not a uniform lawn.
            a.pad(l+6.18f,top-.71f,begin+4.12f,6,4,i%2==0?"moss":"lichen");
            a.pad(w*.5f-5.21f,top-.19f,begin+3.20f,5,4,i%2==0?"lichen":"moss");
            a.pad(l+12.42f,top-.47f,begin+5.89f,5,4,"lichen");
            a.pad(w*.5f-11.88f,top-.44f,begin+9.17f,7,4,"moss");
            a.pad(l+3.88f,top+.23f,begin+7.48f,5,4,"moss");
            if(i==1||i==4)
                a.pad(2.34f,top-.58f,begin+3.42f,7,5,"moss");
            if(i==2||i==3)
                a.pad(-.54f,top-.51f,begin+7.15f,8,5,"lichen");
            if(i==2) a.box("edge",l-3.19f,-3.62f,begin+3.39f,3,3,4);
            if(i==3) a.box("edge",w*.5f+1.51f,-2.87f,begin+2.63f,3,2,4);
            if(i==0){
                a.box("nose",l+5.23f,-3.17f,begin-4.22f,w-9,3,6);
                a.box("felt",l+3.13f,top+.67f,begin-1.48f,w-7,3,4);
                a.pad(l+6.73f,-2.79f,begin-1.68f,6,3,"moss");
                a.pad(w*.5f-6.1f,-2.95f,begin-1.25f,5,3,"lichen");
            }
            if(i==5){
                a.box("edge",l+2.2f,-3.35f,begin+9.38f,w-7,3,6);
                a.pad(1.75f,top+.52f,begin+11.04f,7,3,"moss");
            }
            a.finish(i,cx,cz);
            // Slightly stagger leaf roots and tip angles so the greens do not read as a crop grid.
            float dx=(float)Math.sin(i*3.27)*1.52f, dz=(float)Math.cos(i*2.43)*1.37f;
            a.tuft(l+8.65f+dx,top-.62f,begin+4.58f+dz,3+i%3,-1,i);
            a.tuft(w*.5f-8.62f-dx,top-.53f,begin+5.66f-dz,3+(2*i+1)%3,1,i);
            if(i>0&&i<5) a.tuft(.82f-(i%2)*2.34f+dx,top-.93f,begin+6.16f+dz,5+(i%2),i%2==0?-1:1,i);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS = build();
    /** In-place preview of a slow peristaltic surface wave. Displacement and logic belong to the caller. */
    public static Pose pose(Section s,float age,float crawl) {
        float a = Float.isFinite(crawl)?Math.max(0,Math.min(1,crawl)):0;
        double t = (Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE - .71*s.index();
        if(s.index()>=PROFILE.length)
            return new Pose(s.x(),s.y(),s.z(),
                (float)(.22*Math.sin(.94*s.index())+.045*a*Math.cos(t+.4)),
                .0f, (float)(.32*Math.sin(1.87*s.index())+.06*a*Math.sin(t-.34)));
        if (a==0) return new Pose(s.x(),-.04f,s.z(),0,0,0);
        float pitch = (float)(.053*a*Math.sin(t)), roll = (float)(.0075*a*Math.cos(t+.32));
        float y = -.04f - (float)(10.95*Math.abs(Math.sin(pitch))+23*Math.abs(Math.sin(roll))+.72*a*(.5+.5*Math.cos(t)));
        return new Pose(s.x(),y,s.z()+(float)(.36*a*Math.sin(t-.88)),pitch,0,roll);
    }
}
