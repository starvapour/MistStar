package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Native geometry for the wild, terrestrial stargazer. Forward -Z, up -Y. */
final class AstralEyestalkGeometry {
    static final float SCALE=.395f,FOCUS=5.64f;
    static final int ATLAS=256;
    static final int BODY=0,NECK=1,HUB=2,PETAL=3,STEM=4,FORK=5,CORE=6,SHELL=7,SHEATH=8;
    record Box(String mat,int u,int v,float x,float y,float z,int w,int h,int d,float dx,float dy,float dz){}
    record Section(String id,String parent,int kind,int index,List<Box> boxes){}
    record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz){}
    private static final class Build {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String material,float x,float y,float z,int w,int h,int d){
            b(material,x,y,z,w,h,d,0,0,0);
        }
        void b(String m,float x,float y,float z,int w,int h,int d,float dx,float dy,float dz){
            int width=2*(w+d),height=d+h,u=-1,v=ATLAS;
            for(int i=1;i+width<ATLAS;i++){
                int y0=1;
                for(int j=i;j<=i+width;j++)y0=Math.max(y0,sky[j]);
                if(y0<v){v=y0;u=i;}
            }
            if(u<0 || v+height>=ATLAS)throw new IllegalStateException("Face atlas too small");
            for(int i=u;i<=u+width;i++)sky[i]=v+height+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d,dx,dy,dz));
        }
        void finish(String name,String parent,int kind,int index){
            parts.add(new Section(name,parent,kind,index,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    static final List<Section> SECTIONS=build();
    private static List<Section> build(){
        var a=new Build();
        for(int i=0;i<14;i++){
            int w=i<4?6:i<8?5:i<10?4:i<12?3:2;
            int h=i<5?5:i<9?4:i<12?3:2;
            a.box("skin",-w*.5f,-h,-1.57f,w,h,3);
            a.b("sole",-.5f*(w-1),-1.11f,-1.49f,w-1,1,3,-.14f,.11f,.08f);
            a.b("fold",-.5f*(w+1),-h+.56f,-.57f,w+1,h-1,1,-.34f,.07f,-.05f);
            a.b("back",-.5f*(w-1),-h-.27f,-.74f,w-1,1,2,-.13f,.04f,-.27f);
            if(i<10)for(int side:new int[]{-1,1})
                a.b("crest",side*(w*.5f-.38f)-.5f,-h+.09f,-.7f,1,1,1,-.15f,-.15f,-.13f);
            a.finish("body"+i,"",BODY,i);
        }
        for(int i=0;i<5;i++){
            a.box("skin",-2.5f,-2,-2.14f,5,4,4);
            a.b("fold",-3,-2.5f,-1.38f,6,5,1,-.27f,-.15f,.03f);
            a.b("back",-1.5f,-2.46f,-1.56f,3,1,2,-.04f,-.08f,0);
            a.finish("throat"+i,"",NECK,i);
        }
        a.box("neck",-3,-2.5f,.19f,6,5,4);
        a.box("socket",-3.5f,-3,-.73f,7,6,2);
        a.box("mirror",-2.5f,-2.5f,-1.04f,5,5,1);
        a.finish("hub","",HUB,0);
        // Pleated backing closes the moving gaps behind the independently tilting scales.
        for(int i=0;i<16;i++){
            a.b("neck",-1.5f,-2.91f,-.45f,3,6,1,.12f,-.03f,-.06f);
            a.finish("membrane"+i,"hub",SHEATH,i);
        }
        for(int ring=0;ring<3;ring++)for(int i=0;i<16;i++){
            int w=ring+2;
            int k=i+16*ring;
            float half=w*.5f;
            a.b("fold",-half,-1.5f,-.23f,w,3,1,.08f,.15f,.1f);
            a.b(ring==2?"edge":"mirror",-half,-1.5f,-.77f,w,3,1,.044f,.07f,-.19f);
            a.b(i%3==0?"flash":"scale",-.5f*(w-1),-1.45f,-1.01f,w-1,2,1,.09f,-.11f,-.26f);
            if(ring==2){
                a.b("rim",-1.5f,-1.75f,-.72f,3,1,1,-.12f,-.09f,.04f);
                a.b("back",-1.5f,-1.44f,.57f,3,3,1,-.09f,-.11f,-.18f);
            }
            a.finish("plate"+k,"hub",PETAL,k);
        }
        a.b("stem",-1,-1,-3.34f,2,2,3,-.16f,-.18f,.23f);
        a.b("throat",-.5f,-.5f,-4.24f,1,1,2,.19f,.18f,.13f);
        a.finish("central","hub",STEM,0);
        for(int side:new int[]{-1,1}){
            a.b("stem",-.5f,-.5f,-2.42f,1,1,3,-.16f,-.15f,-.14f);
            a.finish("fork"+side,"hub",FORK,side);
            a.b("core",-1,-1,-1,2,2,2,.10f,.14f,.07f);
            a.b("iris",-.5f,-.56f,-1.43f,1,1,1,.13f,.18f,-.24f);
            a.b("glint",-.92f,-1.04f,-1.42f,1,1,1,-.23f,-.22f,-.3f);
            a.finish("eye"+side,"hub",CORE,side);
            a.b("glass",-1.5f,-1.5f,-1.5f,3,3,3,-.05f,.06f,-.03f);
            a.finish("shell"+side,"hub",SHELL,side);
        }
        return List.copyOf(a.parts);
    }
    private static float sin(double t){return (float)Math.sin(t);}
    private static float cos(double t){return (float)Math.cos(t);}
    private static Pose p(float x,float y,float z,float a,float b,float c){return new Pose(x,y,z,a,b,c,1,1,1);}
    private static float wave(float i,float age,float move){
        return (1.49f+.12f*i)*sin(i*.57f+.47f)+move*(.83f+.055f*i)*sin(age*.23f-i*.67f);
    }
    static float headY(float open){return -7.43f-5.86f*open;}
    static float tilt(float open,float aim){return -.085f-.22f*open-.79f*aim;}
    static Pose pose(Section s,float age,float move,float open,float aim){
        int i=s.index;
        float y=headY(open),z=-11.71f+2.59f*open;
        switch(s.kind){
            case BODY->{
                float x=wave(i,age,move);
                float yaw=(float)Math.atan2(wave(i+.5f,age,move)-wave(i-.5f,age,move),2.27f);
                return p(x,0,-6.64f+2.27f*i,0,yaw,0);
            }
            case NECK->{
                float f=(i+.47f)/5;
                float x=wave(0,age,move)*(1-f);
                return p(x,-2.78f+f*(y+2.78f),-6.64f+f*(z+6.64f),
                        -(float)Math.atan2(-y-2.78f,-z-6.64f),0,0);
            }
            case HUB->{return new Pose(0,y,z,tilt(open,aim),0,0,1.09f,.86f,1);}
            case SHEATH->{
                float t=(float)(i*Math.PI/8);
                float r=3.15f+1.27f*open;
                return new Pose(sin(t)*r,-cos(t)*r,3.61f*(1-open)+.52f*open,
                        -1.31f+1.64f*open,0,t,.85f+.16f*open,1,1);
            }
            case PETAL->{
                int ring=i/16,k=i%16;
                float ang=(float)((k+.085*ring)*Math.PI/8);
                float r=3.23f+2.74f*ring;
                float adjust=.054f*sin(age*.47f+k*.68f+ring*.51f)*open*(1-.76f*aim);
                float slope=(float)Math.atan(r/(2*FOCUS));
                float theta=(1-open)*-1.27f+open*slope+adjust;
                float rad=(1-open)*(2.78f+.21f*r)+open*r;
                float depth=(1-open)*(r-2.48f)+open*(-r*r/(4*FOCUS))-.033f*ring;
                return new Pose(sin(ang)*rad,-cos(ang)*rad,depth,theta,0,ang,
                        (1-open)*(.69f-.15f*ring)+open,1+.19f*ring*open,1);
            }
            case STEM->{return new Pose(0,0,-.04f,0,0,0,1,1,.56f+.44f*open);}
            case FORK,CORE,SHELL->{
                float x=1.86f+(1-aim)*(.74f*open+.29f*sin(age*.18f+i));
                float h=(1-aim)*i*(.46f+.70f*open+.19f*sin(age*.26f));
                float base=-2.16f-1.61f*open;
                float target=-3.71f-(FOCUS-3.71f)*open;
                if(s.kind==FORK){
                    float yaw=-(float)Math.atan2(i*x,base-target);
                    float length=(float)Math.sqrt(x*x+(target-base)*(target-base)+h*h);
                    float pitch=(float)Math.asin(h/length);
                    return new Pose(0,0,base,pitch,yaw,0,1,1,length/2.47f);
                }
                return p(i*x,h,target,0,0,0);
            }
            default->throw new IllegalArgumentException();
        }
    }
}
