package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Stage-only model of a small marine baitfish; no registration, entity state or gameplay. */
public final class BaitfishGeometry {
    private BaitfishGeometry() {}
    public static final String ID = "baitfish";
    public static final int ATLAS = 96;
    public static final float SCALE = 16*.133f/25.21f;
    public static final float CYCLE = 12f;
    public record Box(String material, int u, int v, float x, float y, float z, int w, int h, int d) {}
    public record Section(String id, String parent, float x, float y, float z, int side, List<Box> boxes) {}
    public record Pose(float x, float y, float z, float pitch, float yaw, float roll) {}

    private static final class Atlas {
        final int[] horizon = new int[ATLAS];
        final List<Box> staging = new ArrayList<>();
        final List<Section> result = new ArrayList<>();

        void add(String material, float x, float y, float z, int w, int h, int d) {
            int us = 2*(w+d), vs = h+d, u = -1, v = ATLAS;
            for (int candidate = 1; candidate+us<ATLAS; candidate++) {
                int trough = 1;
                for (int j=candidate;j<=candidate+us;j++) trough=Math.max(trough,horizon[j]);
                if (trough<v) { v=trough; u=candidate; }
            }
            if (u<0 || v+vs>=ATLAS) throw new IllegalStateException("Baitfish native atlas overflow");
            for (int j=u;j<=u+us;j++) horizon[j]=v+vs+1;
            staging.add(new Box(material,u,v,x,y,z,w,h,d));
        }

        void part(String name, String parent,float x,float y,float z,int side) {
            result.add(new Section(name,parent,x,y,z,side,List.copyOf(staging)));
            staging.clear();
        }
    }
    /** Voxel-envelope stations, greedily joined into native model cuboids. */
    private static void fusiform(Atlas a,String mat,int z0,float[] rx,float[] ry) {
        boolean[][][] v=new boolean[8][8][rx.length];
        for(int k=0;k<rx.length;k++) for(int x=0;x<8;x++) for(int y=0;y<8;y++) {
            double dx=(x-3.5)/rx[k], dy=(y-3.5)/ry[k];
            v[x][y][k]=(dx*dx+dy*dy<1);
        }
        for(int k=0;k<rx.length;k++) for(int y=0;y<8;y++) for(int x=0;x<8;x++) {
            if(!v[x][y][k]) continue;
            int w=1,h=1,d=1;
            while(x+w<8 && v[x+w][y][k]) w++;
            boxY: while(y+h<8) {
                for(int px=0;px<w;px++) if(!v[x+px][y+h][k]) break boxY;
                h++;
            }
            boxZ: while(k+d<rx.length) {
                for(int px=0;px<w;px++) for(int py=0;py<h;py++)
                    if(!v[x+px][y+py][k+d]) break boxZ;
                d++;
            }
            for(int px=0;px<w;px++) for(int py=0;py<h;py++) for(int pz=0;pz<d;pz++) v[x+px][y+py][k+pz]=false;
            a.add(mat,x-4,y-4,z0+k,w,h,d);
        }
    }
    private static List<Section> build() {
        var a=new Atlas();
        fusiform(a,"flank",-9,
            new float[]{1.20f,1.74f,1.99f,2.30f,2.68f,2.76f,2.78f,2.68f,2.57f,2.44f,2.30f,2.12f,1.91f,1.56f,1.31f,1.15f},
            new float[]{1.04f,1.44f,2.15f,2.41f,2.83f,3.08f,3.27f,3.33f,3.20f,2.98f,2.72f,2.43f,2.25f,1.91f,1.55f,1.28f});
        // Flexible fin surfaces are native two-sided zero-thickness cuboids with a cutout atlas.
        a.add("dorsal",0,-5.6f,-3.3f,0,3,7);
        a.add("anal",0,1.28f,1.1f,0,3,4);
        a.part("body","",0,0,0,0);
        a.add("pectoral",-3.5f,0,-.4f,4,0,5);
        a.part("left_fin","body",-1.37f,1.05f,-3.35f,-1);
        a.add("pectoral",-.5f,0,-.4f,4,0,5);
        a.part("right_fin","body",1.37f,1.05f,-3.35f,1);
        fusiform(a,"peduncle",-1,
            new float[]{1.55f,1.44f,1.36f,1.24f,1.11f,1.02f},
            new float[]{1.46f,1.40f,1.31f,1.22f,1.16f,1.04f});
        a.part("tail_base","body",0,0,4.86f,0);
        fusiform(a,"tailstem",-1,new float[]{1.11f,1.07f,.97f},new float[]{1.14f,1.13f,1.11f});
        a.add("caudal",0,-4,1.12f,0,8,7);
        a.part("tail_tip","tail_base",0,0,3.23f,0);
        return List.copyOf(a.result);
    }
    public static final List<Section> SECTIONS=build();
    /** phase is fraction of one local display cycle; no swimming, physics or group behavior is changed. */
    public static Pose pose(Section s,float phase) {
        double a=phase*Math.TAU;
        float pitch=0f,yaw=0f,roll=0f;
        switch (s.id()) {
            case "tail_base" -> yaw=(float)(.196*Math.sin(a));
            case "tail_tip" -> yaw=(float)(.272*Math.sin(a-.66));
            case "left_fin","right_fin" -> {
                roll=(float)(s.side()*(.235+.079*Math.sin(a+.6)));
                yaw=(float)(s.side()*(.066+.035*Math.sin(a-.47)));
            }
            default -> {}
        }
        return new Pose(s.x(),s.y(),s.z(),pitch,yaw,roll);
    }
}
