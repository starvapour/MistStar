package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Tiny black ant and a separate silk mesh. Coordinates -Z forward and +Y down. Rendering only. */
public final class ParachuteAntGeometry {
    private ParachuteAntGeometry(){}
    public static final int ATLAS=128, SILK_ATLAS=128, CYCLE=24, SECTORS=12;
    public static final float SCALE=.068f;
    public static final String BODY_TEXTURE="miststar:textures/entity/parachute_ant.png";
    public static final String SILK_TEXTURE="miststar:textures/entity/parachute_ant_canopy.png";
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,String kind,float x,float y,float z,int side,int pair,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible){}
    public record Vec(float x,float y,float z){
        public Vec plus(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float f){return new Vec(x*f,y*f,z*f);}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec unit(){float k=(float)Math.sqrt(dot(this));return k<.000001f?new Vec(0,1,0):mul(1/k);}
    }
    public record Step(Vec end,float yaw,float rise,float down,float lift){}
    public record SilkFace(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int material,int rib,int segment){
        public Vec normal(){return b.sub(a).cross(d.equals(c)?c.sub(a):d.sub(a)).unit();}
    }
    // Anchor is at the posterior tip of the abdominal spinner, not near the head and not on the feet.
    public static final Vec ANCHOR=new Vec(0,-6.78f,10.86f);
    private static final float HIP=-5.45f, UPPER=4.8f, LOWER=5.30f;
    private static final float[] HIP_Z={-3.33f,-.68f,1.83f}, END_Z={-6.14f,-.77f,5.92f}, END_X={7.07f,7.8f,6.95f};
    private static final class Bld{
        final List<Section> nodes=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int u=-1,v=ATLAS,du=2*(w+d),dv=h+d;
            for(int i=1;i+du<ATLAS;i++){
                int j=1;for(int k=i;k<=i+du;k++) j=Math.max(j,sky[k]);
                if(j<v){v=j;u=i;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("body atlas limit");
            for(int i=u;i<=u+du;i++)sky[i]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s>0?x:-x-w,y,z,w,h,d);}
        void done(String id,String parent,String k,float x,float y,float z,int side,int pair){
            nodes.add(new Section(id,parent,k,x,y,z,side,pair,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> anatomy(){
        var a=new Bld();
        a.box("thorax",-2.62f,-7.75f,-4.85f,5,4,7);
        a.box("thorax",-2.08f,-8.44f,-4.25f,4,2,5);
        a.box("collar",-2.1f,-7.62f,-5.9f,4,3,3);
        a.box("waist",-1.02f,-6.15f,1.85f,2,2,4);
        a.box("waist",-1.42f,-6.65f,2.6f,3,3,2);
        a.done("thorax","","main",0,0,0,0,0);
        a.box("back",-3.47f,-2.4f,-1.3f,7,5,7);
        a.box("back",-2.98f,-3.25f,-.02f,6,3,5);
        a.box("back_end",-2.73f,-1.85f,4.5f,5,4,3);
        a.box("back_end",-1.87f,-1.24f,6.6f,4,3,2);
        a.box("spinner",-1.05f,-.37f,7.5f,2,1,2);
        a.done("abdomen","thorax","body",0,-6.41f,3.05f,0,0);
        a.box("face",-2.95f,-2.5f,-3.4f,6,5,6);
        a.box("face",-2.35f,-2.97f,-2.71f,5,2,5);
        a.box("chin",-2.45f,.46f,-4.02f,5,2,3);
        for(int s:new int[]{-1,1}){
            a.side(s,"eye",2.73f,-1.78f,-2.48f,1,2,2);
            a.side(s,"jaw",1.1f,.26f,-5.58f,1,1,3);
        }
        a.done("head","thorax","head",0,-6.24f,-6.02f,0,0);
        for(int s:new int[]{-1,1}){
            String k=s<0?"_n":"_p";
            a.box("antenna",-.38f,-.42f,-3.75f,1,1,4);
            a.done("antenna"+k,"head","antenna",s*1.75f,-1.2f,-2.8f,s,0);
            a.box("tip",-.37f,-.37f,-3.45f,1,1,4);
            a.done("tip"+k,"antenna"+k,"tip",0,-.1f,-3.35f,s,0);
            for(int i=0;i<3;i++){
                String n=k+i;
                a.side(s,"joint",-.5f,-.53f,-.57f,2,1,1);
                a.done("leg"+n,"thorax","pivot",s*2.08f,HIP,HIP_Z[i],s,i);
                a.side(s,"leg",.07f,-.54f,-.48f,5,1,1);
                a.done("femur"+n,"leg"+n,"upper",0,0,0,s,i);
                a.side(s,"leg",-.15f,-.48f,-.46f,5,1,1);
                a.side(s,"joint",3.5f,-.57f,-.53f,2,1,1);
                a.done("tibia"+n,"femur"+n,"lower",s*UPPER,0,0,s,i);
                a.side(s,"toe",-.3f,-.47f,-.37f,1,1,1);
                a.done("toe"+n,"tibia"+n,"toe",s*LOWER,0,0,s,i);
            }
        }
        return List.copyOf(a.nodes);
    }
    public static final List<Section> SECTIONS=anatomy();
    private static float clamp(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float flow(float f){return Float.isFinite(f)?Math.max(-1,Math.min(1,f)):0;}
    private static float ccos(float f){return (float)Math.cos(f);}
    private static float ssin(float f){return (float)Math.sin(f);}
    private static float fphase(float t){return Float.isFinite(t)?(t%CYCLE+CYCLE)%CYCLE/CYCLE:0;}
    private static float acos(float f){return (float)Math.acos(Math.max(-1,Math.min(1,f)));}
    public static Step step(int side,int pair,float age,float walk,float canopy){
        float f=clamp(walk)*(1f-.95f*clamp(canopy));
        float t=fphase(age)+(side<0?.5f:0)+pair*.5f;t-=(float)Math.floor(t);
        float p=t<.59f?0:(t-.59f)/.41f,lift=ssin((float)Math.PI*p)*f;
        float z=END_Z[pair]+.91f*f*(t<.59f?2*t/.59f-1:ccos((float)Math.PI*p));
        float x=side*(END_X[pair]+.31f*lift),y=-.53f-.94f*lift-.93f*clamp(canopy);
        float dx=(x-2.08f*side)*side,dz=z-HIP_Z[pair],dy=y-HIP;
        float h=(float)Math.hypot(dx,dz),d=(float)Math.hypot(h,dy),v=(float)Math.atan2(dy,h);
        float up=v-acos((d*d+UPPER*UPPER-LOWER*LOWER)/(2*d*UPPER)),down=v+acos((d*d+LOWER*LOWER-UPPER*UPPER)/(2*d*LOWER));
        return new Step(new Vec(x,y,z),(float)Math.atan2(-dz*side,dx),up,down,lift);
    }
    public static Pose pose(Section s,float age,float crawl,float canopy){
        float x=s.x,y=s.y,z=s.z,p=0,q=0,l=0,t=fphase(age)*(float)(2*Math.PI);
        switch(s.kind){
            case "head" -> p=-.12f*clamp(canopy);
            case "antenna" -> {p=-.38f+.075f*ssin(t+.31f*s.side);q=s.side*(.27f+.14f*ssin(t));}
            case "tip" -> {p=.63f+.06f*ccos(t);q=s.side*.57f;}
            case "pivot","upper","lower","toe" -> {
                var k=step(s.side,s.pair,age,crawl,canopy);
                switch(s.kind){
                    case "pivot" -> q=k.yaw;
                    case "upper" -> l=s.side*k.rise;
                    case "lower" -> l=s.side*(k.down-k.rise);
                    case "toe" -> l=-s.side*k.down;
                }
            }
            default -> {}
        }
        return new Pose(x,y,z,p,q,l,true);
    }
    /** Silk apex and radii are relative to the render root. Nothing moves or simulates an actual entity. */
    public static Vec canopyPoint(int i,int j,float age,float amount,float breeze){
        float t=fphase(age)*(float)(2*Math.PI);
        float f=clamp(amount),d=flow(breeze);
        float q=j/3f;
        float a=(float)((i%SECTORS)*Math.PI*2/SECTORS);
        float cx=f*(d*3.65f+ssin(t)*.44f),cz=ANCHOR.z+1.19f+f*3.85f;
        float rx=1.57f+f*(13.55f-.75f*d*d),rz=1.99f+f*8.44f;
        float mx=ccos(a),mz=ssin(a);
        float scallop=1.0f+(i%2==0?.0f:-.046f-.30f*(1-f))*q;
        float x=cx+q*rx*mx*scallop, z=cz+q*rz*mz*scallop;
        float height=2.4f+f*21.3f;
        if(j==0)return new Vec(cx==0?0:cx,ANCHOR.y-height,cz);
        float dome=(.97f+f*4.65f)*q*q+.34f*(1-f)*q*(i%2==0?1:-1);
        float y=ANCHOR.y-height+dome+f*(d*mx*q*1.9f+.31f*ssin(2*a+t)*q*q);
        return new Vec(x,y,z);
    }
    private static void membrane(List<SilkFace> out,int k,int j,Vec a,Vec b,Vec c,Vec d){
        if(b.equals(a)){b=c;c=d;d=c;}
        if(b.sub(a).cross(c.sub(a)).y>0){
            if(c.equals(d)){Vec z=b;b=c;c=z;d=z;}
            else {Vec z=b;b=d;d=z;}
        }
        out.add(new SilkFace(a,b,c,d,2+7*k,2+7*j,7,7,0,k,j));
    }
    private static Vec along(Vec p,Vec u,Vec v,float width,int k){
        double t=(k%4+.5)*Math.PI/2;
        return p.plus(u.mul((float)Math.cos(t)*width)).plus(v.mul((float)Math.sin(t)*width));
    }
    private static void filament(List<SilkFace> out,Vec a,Vec b,float wide,int material,int index,int j){
        Vec n=b.sub(a).unit(),u=n.cross(Math.abs(n.y)>.97f?new Vec(0,0,1):new Vec(0,1,0)).unit(),v=n.cross(u).unit();
        float s=wide;
        for(int i=0;i<4;i++){
            Vec aa=along(a,u,v,s,i),ab=along(a,u,v,s,i+1),bb=along(b,u,v,s,i+1),ba=along(b,u,v,s,i);
            var z=ab.sub(aa).cross(ba.sub(aa));
            if(z.dot(aa.sub(a))<0)out.add(new SilkFace(aa,ba,bb,ab,2+material*6,28+i*5,5,5,material,index,j));
            else out.add(new SilkFace(aa,ab,bb,ba,2+material*6,28+i*5,5,5,material,index,j));
        }
    }
    public static List<SilkFace> silk(float age,float unfold,float breeze){
        List<SilkFace> out=new ArrayList<>();
        float s=clamp(unfold),d=flow(breeze);
        for(int k=0;k<SECTORS;k++){
            for(int j=0;j<3;j++){
                Vec a=canopyPoint(k,j,age,s,d),b=canopyPoint(k+1,j,age,s,d),c=canopyPoint(k+1,j+1,age,s,d),v=canopyPoint(k,j+1,age,s,d);
                membrane(out,k,j,a,b,c,v);
                if(k%2==0){
                    Vec lift=new Vec(0,-.04f,0);
                    filament(out,a.plus(lift),v.plus(lift),.092f+.09f*s,1,k,j);
                }
            }
            if(k%2==0){
                Vec outer=canopyPoint(k,3,age,s,d);
                Vec g=ANCHOR.plus(outer.sub(ANCHOR).mul(.53f)).plus(new Vec(d*.86f*s,.32f*s,(k%3-1)*.39f*s));
                filament(out,ANCHOR,g,.11f+.02f*s,2,k,0);
                filament(out,g,outer,.091f+.022f*s,2,k,1);
            }
        }
        return List.copyOf(out);
    }
}
