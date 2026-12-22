package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Tiny bark beetle with six grip points. Local ground plane Y=0, body faces -Z. Render data only. */
public final class PrismBeetleGeometry {
    private PrismBeetleGeometry() {}
    public static final int ATLAS=128, CYCLE=30;
    public static final float SCALE=.0338f;
    // 第96章约五厘米。独立个体按游戏内冥火蚁躯长 0.133 格校准，小须附体仍用 SCALE。
    public static final float FIELD_MAGNIFICATION=3.225f, FIELD_SCALE=SCALE*FIELD_MAGNIFICATION;
    public static final Vec TIP=new Vec(-.71f,-17.6f,.71f);
    public record Vec(float x,float y,float z) {
        public Vec add(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
        public Vec sub(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
        public Vec mul(float v){return new Vec(x*v,y*v,z*v);}
        public Vec cross(Vec b){return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public float dot(Vec b){return x*b.x+y*b.y+z*b.z;}
        public Vec unit(){var d=(float)Math.sqrt(dot(this));return d<1e-6f?new Vec(0,0,1):mul(1/d);}
    }
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,String kind,float x,float y,float z,int side,int pair,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    public record Facet(Vec a,Vec b,Vec c,int u,int v,int ix,boolean crown) {
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Step(Vec foot,float yaw,float rise,float down,float contact) {}
    private static final float HIP=-5.85f,UPPER=5.2f,LOWER=5.75f;
    private static final float[] HIP_Z={-4.95f,-.07f,4.15f};
    private static final float[] FOOT_X={9.05f,10.1f,9.0f}, FOOT_Z={-8.15f,-.35f,7.25f};
    private static final class Builder {
        final List<Section> nodes=new ArrayList<>();
        final List<Box> next=new ArrayList<>();
        final int[] horizon=new int[ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int a=2*(w+d),b=h+d, u=-1,v=88;
            for(int q=1;q+a<ATLAS;q++){
                int k=1;
                for(int j=q;j<=q+a;j++)k=Math.max(k,horizon[j]);
                if(k<v){u=q;v=k;}
            }
            if(u<0||v+b>=88)throw new IllegalStateException("Body atlas full");
            for(int i=u;i<=u+a;i++)horizon[i]=v+b+1;
            next.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(int sign,String m,float x,float y,float z,int w,int h,int d){box(m,sign>0?x:-x-w,y,z,w,h,d);}
        void detail(int sign,String m,int u,int v,float x,float y,float z,int w,int h,int d){
            next.add(new Box(m,u,v,sign>0?x:-x-w,y,z,w,h,d));
        }
        void part(String id,String parent,String kind,float x,float y,float z,int s,int j){
            nodes.add(new Section(id,parent,kind,x,y,z,s,j,List.copyOf(next)));next.clear();
        }
    }
    private static List<Section> build(boolean field){
        var a=new Builder();
        a.box("belly",-4,-7.4f,-8.9f,8,4,15);
        a.box("pronotum",-4.7f,-9.4f,-7.6f,9,4,5);
        a.box("pronotum",-3.7f,-10.1f,-7.45f,7,3,4);
        a.box("shell",-5,-8.5f,-2.5f,10,5,10);
        a.box("shell",-4.05f,-8.85f,6.18f,8,4,3);
        a.box("rim",-3.0f,-9.35f,-1.3f,6,2,7);
        if(field){
            a.detail(1,"collar",45,115,-3.5f,-10.56f,-5.04f,7,2,2);
            for(int side:new int[]{-1,1}){
                a.detail(side,"flank",64,115,4.25f,-7.95f,-1.15f,1,2,6);
                a.detail(side,"clasp",79,115,2.21f,-11.05f,-1.18f,1,2,3);
            }
        }
        a.part("body","","static",0,0,0,0,0);
        a.box("mask",-3.25f,-1.75f,-2.4f,6,3,4);
        a.box("mouth",-2.06f,.38f,-3.5f,4,1,3);
        if(field)for(int side:new int[]{-1,1})
            a.detail(side,"palp",88,115,1.52f,.05f,-4.12f,1,2,2);
        a.part("head","body","head",0,-7.64f,-7.95f,0,0);
        for(int side:new int[]{-1,1}){
            var s=side<0?"_n":"_p";
            a.side(side,"shell",-.1f,-1.4f,-4.3f,5,3,10);
            a.side(side,"shell",.18f,-2.02f,-3.8f,4,2,8);
            a.side(side,"rim",.29f,-1.3f,4.6f,4,2,2);
            if(field){
                a.detail(side,"ridge",95,115,2.85f,-2.39f,-.18f,1,1,5);
                a.detail(side,"tail",108,115,.48f,-2.1f,3.69f,2,1,2);
            }
            a.part("wingcase"+s,"body","shell",0,-8.28f,2.14f,side,0);
            a.box("feeler",-.29f,-.44f,-3.65f,1,1,4);
            a.box("feeler_tip",-.35f,-.48f,-4.78f,1,1,2);
            a.part("feeler"+s,"head","antenna",side*2.3f,-.4f,-1.68f,side,0);
            for(int j=0;j<3;j++){
                String n=s+j;
                a.side(side,"coxa",-.75f,-.8f,-1,2,2,2);
                a.part("pivot"+n,"body","pivot",side*3.8f,HIP,HIP_Z[j],side,j);
                a.side(side,"upper",.27f,-.72f,-.81f,5,2,2);
                a.side(side,"rim",.63f,-.93f,-.43f,3,1,1);
                if(field)a.detail(side,"knee",117,115,3.77f,-1.04f,-.98f,2,2,2);
                a.part("femur"+n,"pivot"+n,"upper",0,0,0,side,j);
                a.side(side,"shin",-.15f,-.58f,-.65f,6,1,2);
                a.side(side,"shin",2.8f,-.78f,-.56f,2,2,1);
                a.side(side,"socket",3.27f,-.83f,-.96f,2,2,2);
                a.side(side,"eye",3.75f,-.87f,-1.32f,1,1,1);
                if(field)a.detail(side,"compound",45+9*j,123,3.17f,-1.11f,-1.63f,2,2,2);
                a.part("shin"+n,"femur"+n,"lower",UPPER*side,0,0,side,j);
                a.side(side,"claw",-.38f,-.75f,-.57f,2,1,2);
                a.side(side,"claw",.58f,-.67f,-.34f,1,1,1);
                a.side(side,"claw_tip",.71f,-.38f,-.26f,1,1,1);
                a.part("hook"+n,"shin"+n,"foot",LOWER*side,0,0,side,j);
            }
        }
        return List.copyOf(a.nodes);
    }
    // 散光背须保持原装配，独立个体使用同一套骨架和附加纹理区
    public static final List<Section> SECTIONS=build(false), FIELD_SECTIONS=build(true);
    private static void facet(List<Facet> f,Vec a,Vec b,Vec c,int i,boolean cap) {
        f.add(new Facet(a,c,b,2+14*(i%9),91+12*(i/9),i,cap));
    }
    private static List<Facet> crystal(){
        // One asymmetrical removable piece, with a pale base, planar sides and an off-centre tip.
        Vec[] lower={
          new Vec(-2.5f,-9,-1.9f),new Vec(-1.1f,-9,-3.45f),new Vec(1.65f,-9,-3.15f),
          new Vec(3.1f,-9,-.28f),new Vec(2.75f,-9,3.0f),new Vec(.17f,-9,3.85f),new Vec(-2.95f,-9,2.25f)};
        Vec[] rim={
          new Vec(-2.31f,-12.9f,-1.7f),new Vec(-.85f,-14,-2.85f),new Vec(1.42f,-13.72f,-2.56f),
          new Vec(2.8f,-13.1f,.5f),new Vec(2.32f,-13.2f,2.8f),new Vec(.32f,-14.04f,3.5f),new Vec(-2.5f,-12.65f,1.62f)};
        Vec tip=TIP;
        List<Facet> f=new ArrayList<>();
        for(int i=0;i<7;i++){int j=(i+1)%7;facet(f,lower[i],rim[i],lower[j],3*i,false);facet(f,lower[j],rim[i],rim[j],3*i+1,false);facet(f,rim[i],tip,rim[j],3*i+2,true);}
        return List.copyOf(f);
    }
    public static final List<Facet> CRYSTAL=crystal();
    public static int color(Facet f,Vec look,float spectrum) {
        Vec d=look.unit();
        float g=clamp(spectrum)*(.50f+.50f*(float)Math.sin(4*(d.x-1.3f*d.z)+f.ix*1.53f));
        int h=f.ix%3,r=255-Math.round(g*(h==0?0:19)),g2=255-Math.round(g*(h==1?4:15)),b=255-Math.round(g*(h==2?1:19));
        return (r<<16)|(g2<<8)|b;
    }
    private static float clamp(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float acos(float x){return (float)Math.acos(Math.max(-1,Math.min(1,x)));}
    public static Step step(int s,int i,float age,float crawl){
        float f=clamp(crawl);
        float phase=((Float.isFinite(age)?age:0)%CYCLE+CYCLE)%CYCLE/CYCLE;
        phase+=(s<0?.5f:0)+i*.5f;phase-=(float)Math.floor(phase);
        float stance=phase<.59f?phase/.59f:0,fly=phase>=.59f?(phase-.59f)/.41f:0;
        float h=phase<.59f?0:(float)Math.sin(Math.PI*fly),swing=(float)Math.cos(Math.PI*fly);
        float stride=(phase<.59f?(-1+2*stance):swing)*f*.79f;
        float z=FOOT_Z[i]+stride,x=FOOT_X[i]*s+.35f*h*f*s,y=-.62f-1.05f*h*f;
        float dx=(x-3.8f*s)*s,dz=z-HIP_Z[i],dy=y-HIP;
        float hor=(float)Math.hypot(dx,dz),d=(float)Math.hypot(hor,dy);
        float angle=(float)Math.atan2(dy,hor);
        float rise=angle-acos((d*d+UPPER*UPPER-LOWER*LOWER)/(2*d*UPPER));
        float down=angle+acos((d*d+LOWER*LOWER-UPPER*UPPER)/(2*d*LOWER));
        return new Step(new Vec(x,y,z),(float)Math.atan2(-dz*s,dx),rise,down,h*f);
    }
    public static Pose pose(Section s,float age,float crawl){
        float x=s.x,y=s.y,z=s.z,p=0,q=0,l=0;
        switch(s.kind){
            case "head" -> p=.045f*clamp(crawl);
            case "antenna" -> {
                float t=Float.isFinite(age)?age:0;
                q=s.side*(.32f+.10f*(float)Math.sin(2*Math.PI*t/CYCLE+.37*s.side));
                p=-.16f+.06f*(float)Math.cos(2*Math.PI*t/CYCLE);
            }
            case "shell" -> l=s.side*.09f;
            case "pivot","upper","lower","foot" -> {
                var step=step(s.side,s.pair,age,crawl);
                switch(s.kind){
                    case "pivot" -> q=step.yaw;
                    case "upper" -> l=s.side*step.rise;
                    case "lower" -> l=s.side*(step.down-step.rise);
                    case "foot" -> l=-s.side*(step.down+.28f*step.contact);
                }
            }
            default -> {}
        }
        return new Pose(x,y,z,p,q,l,true);
    }
}
