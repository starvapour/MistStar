package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Eyeless organic flying disc; +Y down, -Z forward. Model pixels before SCALE. */
public final class LivingFlyingDiscGeometry {
    private LivingFlyingDiscGeometry() {}
    public static final String ID="living_flying_disc";
    public static final int ATLAS=256, CYCLE=8;
    public static final float SCALE=.3125f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,float inset) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            box(mat,x,y,z,w,h,d,0);
        }
        void box(String mat,float x,float y,float z,int w,int h,int d,float inset){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++) top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++) sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d,inset));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    /** Broad asymmetric radial skin chords instead of a flat slab or hard spherical symmetry. */
    private static void tier(Build a,String mat,int radius,int rz,int y,int h,int shiftX,int shiftZ,boolean pocket){
        for(int z=-rz;z<rz;z+=2){
            int dz=Math.min(2,rz-z);
            double p=(z+dz*.5)/(rz-.38);
            double scallop=.72*Math.sin(.66*z+.22*y)+.35*Math.cos(1.03*z-y*.61);
            int half=Math.max(2,(int)Math.round(radius*Math.sqrt(Math.max(.085,1-p*p))+scallop));
            int middle=shiftX+(int)Math.round(.48*Math.sin(z*.37+.18*y));
            int x0=middle-half,x1=middle+half;
            int sliceZ=z+shiftZ;
            int cut=0;
            if(pocket && sliceZ<4 && sliceZ+dz>-4){
                cut=Math.abs(sliceZ)>=3?3:4;
            }
            if(cut!=0){
                a.box(mat,x0,y,sliceZ,-cut-x0,h,dz);
                a.box(mat,cut,y,sliceZ,x1-cut,h,dz);
            } else a.box(mat,x0,y,sliceZ,x1-x0,h,dz);
        }
    }
    private static List<Section> build(){
        var a=new Build();
        tier(a,"dorsalCap",9,8,-5,1,0,-1,false);
        tier(a,"dorsal",13,11,-4,1,-1,-1,false);
        tier(a,"skin",16,13,-3,1,0,-1,false);
        tier(a,"skin",18,15,-2,2,0,0,false);
        tier(a,"outerEdge",17,14,0,1,0,0,false);
        tier(a,"underskin",15,12,1,1,1,0,false);
        tier(a,"belly",12,9,2,1,0,1,false);
        tier(a,"bellyRim",9,7,3,1,0,1,true);
        a.finish("disc","",0,0,0,0);
        // 口床与皱褶封住腹面凹陷
        a.box("mouthBed",-3.46f,-.26f,-2.91f,7,1,6);
        a.box("mouthFold",-3.87f,.27f,-2.1f,2,1,5);
        a.box("mouthFold", 1.83f,.22f,-2.26f,2,1,5);
        a.box("mouthFold",-2.62f,.21f,-3.39f,5,1,1);
        a.box("mouthFold",-2.17f,.29f,2.63f,5,1,1);
        a.box("innerMouth",-1.86f,.67f,-1.98f,4,1,4);
        a.box("crease",-1.14f,1.12f,-1.37f,2,1,3);
        a.box("lip",-4.95f,.71f,-2.73f,2,1,5);
        a.box("lip", 3.21f,.64f,-2.54f,2,1,5);
        a.box("lip",-2.97f,.58f,2.84f,6,1,2);
        a.box("lip",-2.96f,.56f,-4.21f,6,1,2);
        a.box("stud",-3.26f, .72f,-1.51f,1,2,1);
        a.box("stud",-3.39f,.97f, .66f,1,1,1);
        a.box("stud", 2.18f, .83f,-1.25f,1,1,1);
        a.box("stud", 2.16f, .73f,.74f,1,2,1);
        a.box("stud",-1.92f, .94f,-2.5f,1,1,1);
        a.box("stud", .81f, .71f,-2.64f,1,2,1);
        a.box("stud",-1.03f, .72f,2.14f,1,2,1);
        a.box("stud", 1.01f,1.03f,2.03f,1,1,1);
        a.finish("ventral","disc",0,2.78f,0,-1);
        // 唇外一圈根粗尖细的斜刺，错开口内的小齿
        for(int i=0;i<10;i++){
            double angle=i*Math.PI/5+.09;
            int length=i%3==0?3:2;
            a.box("barb",-.5f,-.33f,-.5f,1,length,1);
            a.box("tip",-.5f,length-.64f,-.5f,1,2,1,.23f);
            a.finish("barb_"+i,"disc",(float)Math.sin(angle)*4.6f,3.17f,(float)Math.cos(angle)*4.32f,i+1);
        }
        // 前后体缘略窄，四个侧喷口沿各自的切向偏转
        for(int i=0;i<4;i++){
            a.box("fold",-2.97f,-1.69f,-1.94f,6,1,4);
            a.box("fold",-2.44f, .94f,-1.78f,5,1,4);
            a.box("fold",-2.9f,-.77f,-1.64f,1,2,4);
            a.box("fold",1.96f,-.72f,-1.44f,1,2,4);
            a.box("jet",-2.01f,-.88f,-.37f,4,2,2);
            a.finish("jet_"+i,"disc",i==1?17:i==3?-17:0,-.85f,i==0?14:i==2?-14:0,11+i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static Pose pose(Section s,float age){
        if(s.id.equals("disc"))return new Pose(0,0,0,0,(float)(age%CYCLE*Math.PI*2/CYCLE),0,true);
        if(s.index<0)return new Pose(s.x,s.y,s.z,0,0,0,true);
        int i=s.index-1;
        if(i<10)return new Pose(s.x,s.y,s.z,.52f+.1f*(i%2),(float)(i*Math.PI/5+.09),.10f,true);
        return new Pose(s.x,s.y,s.z,0,(float)((i-10)*Math.PI/2-.23),0,true);
    }
}
