package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Four ventral mouths under the pads, a sealed facial slit and no jaw bone. Forward -Z, up -Y. */
final class FootmawDrakeGeometry {
    static final float SCALE=1;
    static final int ATLAS=512;
    static final int RIBS=0,NECK=1,HEAD=2,TAIL=3,FOOT=4,UPPER=5,LOWER=6;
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
        // The upper ribs flex with each breath. The back remains a distinct green mantle.
        a.box("flank",-10,-6,-15,20,13,30);
        a.box("belly",-8,5,-11,16,4,22);
        a.box("flank",-9,-5,-17,18,11,6);
        a.box("flank",-8,-5,11,16,10,6);
        a.box("herb",-9,-8,-14,18,4,27);
        a.box("green",-7,-9,-10,14,2,20);
        a.box("green",-5,-9.55f,-6,10,1,12);
        for(int side:new int[]{-1,1}){
            a.box("chest",side*7-1.5f,3,-14,3,5,9);
            for(int i=0;i<6;i++){
                float z=i*4.7f-12.68f;
                int h=i==2||i==4?8:i==5?5:7;
                a.b("navy",side*9.64f-.5f,-6.2f,z,1,h,2,-.13f,.05f,.01f);
                a.b("blue",side*9.69f-.5f,h-6.48f,z+.89f,1,3,1,-.15f,.03f,.08f);
                a.b("navy",side*8.89f-1.5f,-8.14f,z,3,2,2,-.2f,.02f,0);
                a.box("blue",side*6.64f-1.5f,-8.32f,z-.82f,3,1,2);
                if(i>0 && i<5){
                    a.b("navy",side*5.37f-1.5f,-9.21f,z-.92f,3,1,2,.02f,-.04f,.02f);
                    if(i==3 || i==2)a.b("navy",side*3.73f-1.5f,-9.7f,z-1.58f,3,1,1,0,-.02f,.14f);
                }
            }
            for(int j=0;j<4;j++){
                float z=-9.1f+j*6.12f+(j==1?-1.26f:j==2?.68f:0);
                float h=-2.22f+(j%2)*2.57f+(j==3?-3.16f:j==0?1.16f:0);
                float x=side*10.04f;
                a.b("sacbase",x-1,h-2,z-2,2,4,4,-.12f,-.18f,-.08f);
                a.b("sac",x+side*.91f-1,h-1.69f,z-1.56f,2,3,3,-.23f,-.05f,-.13f);
                a.b("glaze",x+side*1.38f-.5f,h-1.46f,z-1.14f,1,1,1,-.08f,-.11f,-.05f);
                a.b("fluid",x+side*.52f-.5f,h+.92f,z-.42f,1,2+j%2,1,-.22f,.1f,-.2f);
                if(j==1 || j==3)continue;
                a.b("sacbase",side*8.8f-1,-7.87f,z-1.5f,2,3,3,.12f,-.05f,-.11f);
                a.b("sac",side*9.27f-1,-8.21f,z-1,2,2,2,-.13f,.18f,-.12f);
            }
        }
        a.finish("ribs","",RIBS,0);
        for(int i=0;i<7;i++){
            int w=i==0?10:i<3?8:i<5?7:6;
            a.box("flank",-w*.5f,-w*.5f,-2.51f,w,w,5);
            a.b("herb",-w*.5f+.5f,-w*.5f-.15f,-2.5f,w-1,2,5,0,.15f,.04f);
            a.b("belly",-(w-2)*.5f,w*.5f-1.3f,-2.5f,w-2,2,5,-.05f,.12f,-.02f);
            a.b("navy",-(w-1)*.5f,-w*.5f-.52f,-.52f,w-1,1,1,0,-.04f,.04f);
            for(int side:new int[]{-1,1}){
                a.b("navy",side*(w*.5f-.3f)-.5f,-w*.5f+.32f,-.32f,1,w-1,1,-.05f,0,.24f);
                if((i&1)==0)a.b("sac",side*(w*.5f+.08f)-1,.06f,-1.6f,2,2,2,-.19f,-.16f,-.24f);
            }
            a.finish("neck"+i,"",NECK,i);
        }
        a.box("face",-5,-3.5f,-3,10,7,8);
        a.box("herb",-4,-4.15f,-3,8,3,7);
        a.box("navy",-3,-4.31f,-1.5f,6,2,1);
        a.box("jaw",-4,-.55f,-6,8,4,4);
        a.box("throat",-3,2.14f,-5,6,2,7);
        // A crooked nasal ridge above a sealed, stepped smile. No movable jaw.
        a.b("nose",-.97f,-2.14f,-6.22f,3,3,3,-.08f,.02f,.07f);
        a.b("nose",-1.86f,-1.38f,-7,3,2,2,-.13f,.08f,.01f);
        a.b("slit",-.97f,-1.16f,-7.16f,1,1,1,-.15f,-.21f,0);
        a.b("slit",.57f,-1.45f,-6.42f,1,1,1,-.21f,-.17f,0);
        a.b("slit",-2.55f,1.67f,-6.15f,5,1,1,.04f,-.32f,-.04f);
        for(int s:new int[]{-1,1}){
            a.b("slit",s*2.81f-.5f,1.12f,-6.18f,1,1,1,.13f,-.06f,-.06f);
            a.b("slit",s*3.48f-.5f,.56f-.28f*s,-6.19f,1,1,1,-.09f,-.12f,-.05f);
            a.b("navy",s*4.04f-1,-3.06f,-4.8f,2,5,4,.47f,.16f,.2f);
            // The 3.5-pixel globe corresponds to a volleyball, with vapour at the rim.
            a.b("eye",s*3.63f-2,-3.57f,-6.29f,4,4,4,-.26f,-.26f,-.26f);
            a.b("iris",s*3.71f-1.5f,-3.04f,-6.34f,3,3,1,.01f,.01f,-.04f);
            a.b("pupil",s*3.67f-1,-2.55f,-6.46f,2,2,1,-.19f,.12f,-.05f);
            a.b("glint",s*3.65f-1.03f,-2.68f,-6.55f,1,1,1,-.15f,-.13f,-.03f);
            a.b("brow",s*3.08f-1.5f,-4.05f,-6.15f,3,1,4,.03f,.15f,-.17f);
            a.b("navy",s*2.47f-.65f,-3.51f,-6.34f,1,1,3,.18f,.13f,.05f);
            a.b("nose",s*1.35f-.55f,-2.89f,-5.48f,1,2,3,.11f,.14f,.15f);
            a.b("herb",s*4.26f-1,-4.6f,-4.92f,2,2,4,-.1f,-.2f,.1f);
            a.b("navy",s*4.91f-.5f,-2.95f,.42f,1,5,2,-.22f,.05f,-.12f);
            a.b("sac",s*4.87f-1,.09f,-1.87f,2,2,2,-.19f,.13f,-.05f);
        }
        a.finish("head","",HEAD,0);
        for(int i=0;i<7;i++){
            int w=12-i*2;if(i>4)w=7-i+1;
            a.box("flank",-w*.5f,-w*.5f,-2.62f,w,w,5);
            a.b("herb",-w*.5f+.5f,-w*.5f-.12f,-2.46f,w-1,1,5,.03f,.1f,0);
            if(i%2==0 || i==1)a.b("navy",-w*.5f,-w*.5f-.21f,-.82f,w,w-1,2,.09f,.12f,-.11f);
            if(i<5)a.b("belly",-w*.5f+.5f,w*.5f-.64f,-2.48f,w-1,1,5,.03f,.08f,-.11f);
            a.finish("tail"+i,"",TAIL,i);
        }
        for(int i=0;i<4;i++){
            int s=(i&1)==0?-1:1;
            a.box("flank",-4,-1.4f,-4.5f,8,11,9);
            a.b("green",-3.5f,-2.23f,-3.5f,7,3,7,.08f,.11f,.14f);
            a.b("navy",s*3.88f-.5f,1,-3.5f,1,2,7,-.06f,.07f,.04f);
            a.b("navy",s*3.89f-.5f,3,-2.5f,1,1,3,-.08f,.09f,.13f);
            a.b("sac",s*3.92f-1,5,-1.6f,2,3,3,-.24f,-.12f,-.09f);
            a.finish("upper"+i,"",UPPER,i);
            a.box("leg",-3,-1.32f,-3,6,9,6);
            a.b("navy",-3,2,-3,6,2,6,.11f,-.05f,.11f);
            a.b("leg",-2.5f,6.28f,-2.5f,5,2,5,.19f,.03f,.1f);
            a.finish("lower"+i,"",LOWER,i);
            a.box("leg",-3.5f,-1,-4.5f,7,3,9);
            a.b("navy",-3,-.48f,-5,6,2,10,.04f,-.06f,.03f);
            // Long oval rim around a true hollow. The hooks end above its contact plane.
            a.box("gland",-2.5f,1.33f,-3.5f,5,1,7);
            a.b("throat",-1.5f,1.43f,-2.5f,3,1,5,0,0,0);
            for(int side:new int[]{-1,1}){
                a.box("pad",side*3-1,1,-3.5f,2,3,7);
                a.box("pad",-2.5f,1,side*4-1,5,3,2);
                a.b("fluid",side*1.88f-.5f,2.2f,-3,1,1,6,-.13f,.25f,0);
                for(int j=-1;j<=1;j++){
                    a.b("hook",side*1.39f-.5f,2.24f,j*1.9f-.5f,1,1,1,-.16f,.24f,-.18f);
                    a.b("tip",side*.96f-.5f,2.89f,j*1.9f-.5f,1,1,1,-.21f,-.19f,-.22f);
                }
            }
            a.finish("foot"+i,"",FOOT,i);
        }
        return List.copyOf(a.parts);
    }
    private static float sin(double a){return (float)Math.sin(a);}
    private static float cos(double a){return (float)Math.cos(a);}
    private static Pose pose(Section part,float age,float stride,float drink,float kick,float roll,float fear,float feed,float look){
        int i=part.index;
        float step=age*.225f;
        float shake=sin(age*.72)*roll+sin(age*1.35)*fear*.16f;
        float breath=sin(age*.117)+sin(age*.74)*fear*.38f;
        float y=-24.2f+drink*1.2f+fear*1.1f+roll*3.2f-.48f*stride*cos(2*step);
        float sway=sin(age*.061f)*1.24f+shake*2.8f;
        float bow=drink*4.2f+fear*3.7f+feed*1.42f;
        float z=-30+1.65f*drink+1.39f*fear+4.2f*look;
        float a=0,b=0,c=0,x=0,sy=1,sz=1;
        switch(part.kind){
            case RIBS->{
                sy=1+breath*.024f;
                c=sin(age*.77)*.013f*fear;
                z=0;
            }
            case HEAD->{
                y+=-15.43f+bow+breath*.14f+shake*1.5f;
                b=-.12f*sin(age*.061)-shake*.41f-2.06f*look;
                x=sway+2.04f*look;
                a=.085f+drink*.18f+fear*.07f+feed*.14f;
                c=shake*.31f;
            }
            case NECK->{
                float t=(i+.46f)/7;
                x=t*sway+2.04f*t*t*t*look;
                float dy=-12.43f+bow+breath*.14f+shake*1.5f;
                float dz=z+14.6f;
                y+=-3+t*dy-1.14f*sin(t*3.142f);
                z=-12+t*dz;
                a=(float)Math.atan2(dy-3.58f*cos(t*3.142f),-dz);
                b=(float)Math.atan2(sway,dz*-1)*-1-t*t*t*look*.84f;
            }
            case TAIL->{
                x=sin(age*.079f-i*.34f)*(i*.71f+.35f);
                y+=(2.58f*i)-.16f*(i*i)+1.47f*sin(age*.108-i*.36);
                z=15.4f+3.71f*i;
                a=-.39f+i*.043f;
                b=-.17f*cos(age*.079f-i*.34f);
            }
            case FOOT,UPPER,LOWER->{
                int sign=(i&1)==0?-1:1;
                float center=i<2?-10.05f:10.78f;
                float dir=i<2?1:-1;
                float phase=step+(i==0 || i==3?0:3.14159265f);
                float lift=Math.max(0,sin(phase))*stride;
                float strike=i==1?kick:0;
                float taste=i==1?feed:0;
                float pond=i==1?drink:0;
                float fly=roll*(1.5f+.58f*sin(age*.43f+i));
                float ankle=-4-3.1f*lift-9.2f*strike-fly;
                float pos=center+3.44f*stride*cos(phase)-11.4f*strike-3.3f*pond-1.16f*taste+fly*dir;
                float kneeY=(ankle+y+3.3f)*.5f-lift-1.43f*strike;
                float kneeZ=(center+pos)*.5f+dir*(1.32f+2*lift)-strike*5.3f;
                x=sign*8.89f;
                if(part.kind==FOOT){
                    y=ankle;z=pos;a=-1.29f*strike-.18f*lift;
                }else{
                    float dy,dz;
                    if(part.kind==UPPER){
                        y+=3.3f;z=center;dy=kneeY-y;dz=kneeZ-z;
                        sy=(float)Math.hypot(dy,dz)/8.36f;
                    }else{
                        y=kneeY;z=kneeZ;dy=ankle-y-.26f*strike;dz=pos-z+2.3f*strike;
                        sy=(float)Math.hypot(dy,dz)/8.02f;
                    }
                    a=(float)Math.atan2(dz,dy);
                }
            }
        }
        return new Pose(x,y,z,a,b,c,1,sy,sz);
    }
    static Pose[] frame(float age,float stride,float drink,float kick,float roll,float fear,float feed,float look){
        var f=new Pose[SECTIONS.size()];
        float lean=1.31f*roll*sin(age*.33f),C=cos(lean),S=sin(lean);
        float bottom=Float.NEGATIVE_INFINITY;
        for(int i=0;i<f.length;i++){
            var s=SECTIONS.get(i);
            var p=pose(s,age,stride*(1-kick)*(1-drink)*(1-roll)*(1-feed)*(1-look),drink,kick,roll,fear,feed,look);
            if(roll>0){
                float x=C*p.x-S*(p.y+21),y=S*p.x+C*(p.y+21)-21;
                p=new Pose(x,y,p.z,p.pitch,p.yaw,p.roll+lean,p.sx,p.sy,p.sz);
                float A=sin(p.pitch),a=cos(p.pitch),B=sin(p.yaw),b=cos(p.yaw),D=sin(p.roll),d=cos(p.roll);
                float qx=D*b*p.sx,qy=(D*B*A+d*a)*p.sy,qz=(D*B*a-d*A)*p.sz;
                for(var q:s.boxes)bottom=Math.max(bottom,y+qx*(q.x+(qx>0?q.w+q.dx:-q.dx))
                        +qy*(q.y+(qy>0?q.h+q.dy:-q.dy))+qz*(q.z+(qz>0?q.d+q.dz:-q.dz)));
            }
            f[i]=p;
        }
        if(roll>0)for(int i=0;i<f.length;i++){
            var p=f[i];f[i]=new Pose(p.x,p.y-bottom,p.z,p.pitch,p.yaw,p.roll,p.sx,p.sy,p.sz);
        }
        return f;
    }
}
