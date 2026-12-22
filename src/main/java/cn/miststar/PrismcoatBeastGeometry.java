package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Forest quadruped. Model coordinates use positive Y down and negative Z forward. */
public final class PrismcoatBeastGeometry {
    private PrismcoatBeastGeometry(){}
    public static final float SCALE=.65f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        int u=1,v=1,hmax;
        void box(String mat,float x,float y,float z,int w,int h,int d){
            if (u+2*(w+d)>=256) { u=1;v+=hmax+1;hmax=0; }
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
            u+=2*(w+d)+1;hmax=Math.max(hmax,h+d);
        }
        void end(String id,String parent,float x,float y,float z,int i) {
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("coat",-4,-3,-7.5f,8,7,16);
        a.box("back",-3.5f,-3.58f,-6.8f,7,2,14);
        a.box("belly",-3.4f,2.16f,-6,7,3,13);
        a.box("haunch",-4.27f,-2.81f,4.53f,9,6,5);
        a.box("neck",-3.16f,-3.2f,-10.6f,6,6,6);
        a.box("bib",-2.51f,.56f,-9.4f,5,4,3);
        a.end("body","",0,-10,0,0);
        a.box("head",-3.65f,-2.28f,-5.2f,7,4,8);
        a.box("brow",-3.1f,-2.77f,-4.23f,6,1,5);
        a.box("nose",-2.94f,-1.42f,-7.13f,6,3,4);
        a.box("lip",-2.54f,.86f,-6.94f,5,1,4);
        for(int side:new int[]{-1,1})a.box("nostril",1.86f*side-.5f,-1.35f,-7.25f,1,1,1);
        a.end("head","body",0,-.7f,-9.9f,0);
        for(int side:new int[]{-1,1}){
            a.box("orbit",-1.46f,-1.86f,-1.98f,3,4,4);
            a.box("iris",side<0?-2.12f:.11f,-1.54f,-2.04f,2,3,4);
            a.box("pupil",side<0?-2.27f:1.26f,-1.03f,-.86f,1,2,2);
            a.end("eye"+side,"head",3.62f*side,-.61f,-2.56f,side);
            for(int i=0;i<2;i++){
                int n=side* (i+1);
                float x=(i==0?3:3.27f)*side,z=i==0?-5.43f:6.53f;
                a.box("leg",-1.45f,-1,-1.68f,3,5,3);
                a.box("ankle",-1.04f,3.02f,-1.19f,2,5,2);
                a.end("leg"+n,"",x,-9,z,n);
                a.box("paw",-1.45f,-2,-1.81f,3,2,3);
                for(int j=0;j<3;j++)a.box("claw",-1.47f+j,-1.05f,-2.64f+(j==1?-.32f:0),1,1,2);
                a.end("foot"+n,"",x,0,z,n);
            }
            for(int i=0;i<3;i++) {
                a.box("socket",-.68f,-.84f,-.83f,1,2,2);
                a.end("socket"+side+"_"+i,"body",side*4.05f,-1,-4+i*4,side);
            }
            for(int row=0;row<2;row++) for(int j=0;j<8;j++){
                int index=side*(j+1+8*row);
                int h=(row==0?5:4)+((j*5+row)%3)-(index==11?1:0);
                a.box(row==0?"mantle":"lock",-.5f,-.19f,-1.04f,1,h,2);
                a.box("tips",-.52f,h-.62f,-.78f,1,2,1);
                a.end("lock"+index,"body",side*(row==0?4.12f:4.23f),row==0?-2.44f:-.72f,-6.57f+j*1.93f+row*.37f,index);
            }
        }
        a.box("tail",-1.45f,-.98f,-1.07f,3,2,6);
        a.end("tail","body",0,-1.76f,8.52f,0);
        for(int i=0;i<5;i++){
            a.box("mane",-.5f,-.73f,-1,1,2,7-Math.abs(i-2)%2);
            a.box("tips",-.44f,-.48f,4.79f-Math.abs(i-2)%2,1,1,2);
            a.end("brush"+i,"tail",(i-2)*.59f,(i%2)*.46f,4.2f,i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static final List<Box> QUILL=List.of(
            new Box("shaft",1,205,-.5f,-.5f,-2,1,1,7),
            new Box("tip",21,205,-.47f,-.46f,4.95f,1,1,2),
            new Box("fin",32,205,-1.51f,-.52f,-2.68f,3,1,2),
            new Box("fin",47,205,-.49f,-1.47f,-2.56f,1,3,2));
    public static Pose pose(Section section,float age,float walk,float aim){
        var id=section.id;
        int n=section.index;
        float t=(float)(age*Math.PI/29),wave=(float)Math.sin(t),x=section.x,y=section.y,z=section.z;
        float p=0,j=0,r=0;
        if(id.equals("body")) { y+=aim*1.37f;r=-aim*.19f; }
        if(id.equals("head")) { p=-.34f*aim;j=.13f*wave; }
        if(id.startsWith("eye")) {
            j=(float)Math.sin(t*.7+n)*.53f+n*.35f;
            r=n*(-.62f*aim+.16f*wave);
        }
        if(id.startsWith("leg") || id.startsWith("foot")){
            float a=(n==1 || n==-2?wave:-wave)*walk;
            float lift=Math.max(0,a)*1.23f;
            z+=walk*(float)Math.cos(t)*(n==1 || n==-2?1:-1)*1.12f;
            y-=lift;
            if(id.startsWith("leg")) y+=.78f*aim;
        }
        if(id.startsWith("lock")){
            float raise=n==3 || n==4 || n==11 || n==12 ? aim:0;
            r=-Math.signum(n)*(.13f+.042f*(float)Math.cos(t+n)+1.13f*raise);
            p=.048f*(float)Math.sin(t+n*.4f);
        }
        if(id.equals("tail")) { p=-.19f;j=.22f*wave; }
        if(id.startsWith("brush")) {
            p=-.17f-.05f*(n%2);
            j=.25f*(float)Math.sin(t-.64+n*.17)+.05f*(n-2);
        }
        return new Pose(x,y,z,p,j,r,true);
    }
}
