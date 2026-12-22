package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Uneven ochre lithomorph with no conventional legs; +Y down, -Z forward. Model pixels before SCALE. */
public final class RuststoneCreatureGeometry {
    private RuststoneCreatureGeometry() {}
    public static final String ID="ruststone_creature";
    public static final int ATLAS=256, CYCLE=144;
    public static final float SCALE=.69f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++) top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++) sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    private static void layer(Build a,String m,int w,int d,int h,float y,float x,float z,int skew){
        int[] cuts={-d,-Math.round(.60f*d),0,Math.round(.58f*d),d};
        int[] sides={w-2,w,w-1+skew,w-2};
        for(int k=0;k<4;k++){
            int r=sides[k];
            a.box(m,x-r+(k==1?.47f:0),y,z+cuts[k],2*r,h,cuts[k+1]-cuts[k]);
        }
    }
    private static void stone(Build a,int w,int d,int h,int code){
        layer(a,"lower",w-1,d,3,1.03f,.17f,.13f,-1);
        layer(a,"rust",w,d,h-3,4.03f-h,-.08f,.42f,code%2);
        layer(a,"rustHigh",w-1,d-1,2,2.03f-h,.4f-(code%3)*.34f,.01f,code%2);
        if(code!=1 && code!=4)
            layer(a,code==3?"patina":"rustHigh",w-2,d-2,2,.03f-h,-.35f+code*.11f,.13f,0);
        // Thin eroded shelves. Each stone breaks differently rather than repeating a tile.
        if(code!=2) a.box("chip",-w-.53f,-h*.48f,-d*.61f,2,2,3);
        if(code!=4) a.box("chip",w-1.04f,-h*.27f,.73f,2,2,3);
        if(code==3) a.box("chip",-3.02f,-h-.59f,-d*.45f,5,1,2);
        if(code==2) a.box("chip",1.91f,-h+.08f,-d*.28f,2,2,4);
        if(code==5) a.box("patina",-.83f,-h-.48f,d*.26f,4,1,2);
    }
    private static List<Section> build(){
        var a=new Build();
        // Broad fixed underbody. All moving chunks overlap this connected compressed base.
        layer(a,"sole",9,9,3,-3.04f,.32f,.16f,0);
        layer(a,"base",10,10,4,-7.04f,-.09f,-.27f,0);
        layer(a,"base",9,9,3,-10.04f,.31f,.07f,0);
        layer(a,"lower",8,8,4,-14.04f,.51f,0,0);
        a.box("sole",-9.17f,-2.17f,-3.34f,5,2,6);
        a.box("sole",5.65f,-2.01f,-5.53f,5,2,7);
        a.box("sole",-5.19f,-2.22f,6.84f,7,2,5);
        a.finish("base","",0,0,0,-1);
        stone(a,7,6,7,0);
        // Two matte pale-green, striated insets are on the anterior face and never emissive.
        a.box("eyeSocket",-5.56f,-3.88f,-6.31f,5,2,2);
        a.box("eyeSocket",.63f,-3.65f,-6.19f,5,2,2);
        a.box("stripeEye",-5.01f,-3.40f,-6.52f,4,1,1);
        a.box("stripeEye",1.14f,-3.24f,-6.42f,4,1,1);
        a.finish("front","base",0,-7.73f,-8.34f,0);
        stone(a,5,5,6,1);a.finish("foreL","base",-8.59f,-6.08f,-3.96f,1);
        stone(a,6,6,8,2);a.finish("shoulderR","base",7.68f,-9.40f,-3.12f,2);
        stone(a,7,6,8,3);a.finish("crown","base",-.98f,-12.09f,1.28f,3);
        stone(a,5,5,7,4);a.finish("rearL","base",-7.12f,-7.36f,6.97f,4);
        stone(a,6,6,6,5);a.finish("rearR","base",4.84f,-7.84f,7.11f,5);
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    private static double unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    /** A fixed-root display of slow, offset shell shifts. No forward motion or behavior is implemented. */
    public static Pose pose(Section s,float age,float amount){
        if(s.index<0)return new Pose(s.x,s.y,s.z,0,0,0,true);
        double u=unit(amount),t=u==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        int i=s.index;
        double p=t-.68*i;
        double g=.5+.5*Math.sin(p);
        double x=Math.sin(p+.7)*(.83+.23*(i%3))*u;
        double z=Math.cos(p+.19)*(i==0?1.77:1.40)*u;
        double y=-g*(i==3?1.04:.56)*u;
        return new Pose((float)(s.x+x),(float)(s.y+y),(float)(s.z+z),
            (float)(.109*u*Math.sin(p-.44)),(float)(.072*u*Math.cos(p+.24)),(float)(.091*u*Math.sin(p+.73)),true);
    }
}
