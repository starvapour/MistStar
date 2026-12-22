package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Standalone visual rig. External morphology only; no sensor function, behavior or registration. */
public final class TripleTubeFishGeometry {
    private TripleTubeFishGeometry(){}
    public static final String ID="triple_tube_fish";
    public static final int ATLAS=160;
    public static final float SCALE=.47f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,int side,String tag,Pose neutral,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public static Pose at(float x,float y,float z){return new Pose(x,y,z,0,0,0);}
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Box> boxes=new ArrayList<>();
        final List<Section> out=new ArrayList<>();
        void add(String m,float x,float y,float z,int w,int h,int d){
            int W=2*(w+d),H=h+d,u=-1,v=ATLAS;
            for(int i=1;i+W<ATLAS;i++){
                int a=1;for(int j=i;j<=i+W;j++)a=Math.max(a,skyline[j]);
                if(a<v){v=a;u=i;}
            }
            if(u<0||v+H>=ATLAS)throw new IllegalStateException("triple tube atlas overflow");
            for(int i=u;i<=u+W;i++)skyline[i]=v+H+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void part(String n,String p,int s,String k,Pose po){
            out.add(new Section(n,p,s,k,po,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static void volume(Atlas a,String m,int z0,float[] rx,float[] ry){
        boolean[][][] state=new boolean[10][10][rx.length];
        for(int z=0;z<rx.length;z++)for(int x=0;x<10;x++)for(int y=0;y<10;y++){
            double u=(x-4.5)/rx[z],v=(y-4.5)/ry[z];
            state[x][y][z]=u*u+v*v<1;
        }
        for(int z=0;z<rx.length;z++)for(int y=0;y<10;y++)for(int x=0;x<10;x++){
            if(!state[x][y][z])continue;
            int w=1,h=1,d=1;
            while(x+w<10&&state[x+w][y][z])w++;
            ydir:while(y+h<10){
                for(int i=0;i<w;i++)if(!state[x+i][y+h][z])break ydir;
                h++;
            }
            zdir:while(z+d<rx.length){
                for(int i=0;i<w;i++)for(int j=0;j<h;j++)if(!state[x+i][y+j][z+d])break zdir;
                d++;
            }
            for(int i=0;i<w;i++)for(int j=0;j<h;j++)for(int k=0;k<d;k++)state[x+i][y+j][z+k]=false;
            a.add(m,x-5,y-5,z0+z,w,h,d);
        }
    }
    private static Pose axis(float x,float y,float z,float dx,float dy,float dz){
        float l=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        return new Pose(x,y,z,(float)-Math.asin(dy/l),(float)Math.atan2(dx,dz),0);
    }
    private static void organ(Atlas a,String n,int s,Pose p,boolean dorsal){
        // These are continuous skin volumes with smooth closed caps; no inner channels or operating parts.
        a.add("tube_root",-1.46f,-.98f,-.85f,3,2,2);
        a.add("tube_root",-.96f,-1.48f,-.85f,2,3,2);
        a.add("tube_shaft",-1.03f,-.52f,.83f,2,1,dorsal?4:5);
        a.add("tube_shaft",-.53f,-1.00f,.83f,1,2,dorsal?4:5);
        a.add("tube_tip",-.58f,-.56f,dorsal?4.56f:5.47f,1,1,1);
        a.part(n,"body",s,"external_tube",p);
    }
    private static List<Section> build(){
        var a=new Atlas();
        volume(a,"body",-11,
          new float[]{1.44f,1.98f,2.48f,2.85f,3.31f,3.61f,3.79f,3.85f,3.92f,3.88f,3.76f,3.56f,3.39f,3.19f,2.87f,2.54f,2.22f,1.75f,1.39f},
          new float[]{1.46f,2.05f,2.74f,3.15f,3.70f,4.05f,4.29f,4.50f,4.57f,4.48f,4.32f,4.04f,3.73f,3.35f,2.99f,2.65f,2.28f,1.85f,1.45f});
        a.add("eye",-3.42f,-1.42f,-7.95f,1,2,2);
        a.add("eye",2.42f,-1.42f,-7.95f,1,2,2);
        a.add("anal_fin",0,2.31f,1.5f,0,3,5);
        a.part("body","",0,"body",at(0,0,0));
        for(int s:new int[]{-1,1}){
            String k=s==-1?"left":"right";
            a.add("pectoral",s<0?-5.4f:-.6f,0,-.24f,6,0,6);
            a.part(k+"_pectoral","body",s,"pectoral",at(s*2.39f,1.52f,-2.02f));
        }
        organ(a,"left_tube",-1,axis(-2.61f,-2.24f,-2.64f,-.95f,-.25f,-.53f),false);
        organ(a,"right_tube",1,axis(2.61f,-2.24f,-2.64f,.95f,-.25f,-.53f),false);
        organ(a,"dorsal_tube",0,axis(0,-3.56f,-.94f,.0f,-.92f,.43f),true);
        volume(a,"tail_shank",-1,new float[]{1.69f,1.57f,1.41f,1.30f,1.21f,1.16f},new float[]{1.72f,1.57f,1.46f,1.34f,1.23f,1.14f});
        a.part("tail_shank","body",0,"shank",at(0,0,5.62f));
        volume(a,"tail_joint",-1,new float[]{1.16f,1.06f,.97f},new float[]{1.18f,1.11f,1.04f});
        a.add("caudal",0,-4.0f,1.39f,0,8,8);
        a.part("tail_fan","tail_shank",0,"fan",at(0,0,3.42f));
        return List.copyOf(a.out);
    }
    public static final List<Section> SECTIONS=build();
    /** Phase is a pose fraction only: a quiet articulated tail, not locomotion or reactive sensing. */
    public static Pose pose(Section s,float phase){
        var t=s.neutral;double a=Math.TAU*phase;
        if(s.tag.equals("shank"))return new Pose(t.x,t.y,t.z,0,(float)(.128*Math.sin(a)),0);
        if(s.tag.equals("fan"))return new Pose(t.x,t.y,t.z,0,(float)(.205*Math.sin(a-.60)),0);
        if(s.tag.equals("pectoral"))return new Pose(t.x,t.y,t.z,-.04f,s.side*-.16f,s.side*(.16f+(float)(.035*Math.sin(a+.4))));
        return t;
    }
}
