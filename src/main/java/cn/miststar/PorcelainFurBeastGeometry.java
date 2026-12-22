package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** A single massive adult interpretation, hefty pale cover panels and long fur in their seams. +Y down. */
public final class PorcelainFurBeastGeometry {
    private PorcelainFurBeastGeometry() {}
    public static final String ID="porcelain_fur_beast";
    public static final int ATLAS=512,CYCLE=92;
    public static final float SCALE=1.375f, UPPER=10.15f, LOWER=9.35f, SOLE=2.36f, FLOOR=22.38f, HIP=2.7f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz) {}
    public record Section(String id,String parent,float x,float y,float z,int kind,int leg,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void b(String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++)top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++)sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d,ix,iy,iz));
        }
        void box(String mat,float x,float y,float z,int w,int h,int d){b(mat,x,y,z,w,h,d,0,0,0);}
        void add(String id,String parent,float x,float y,float z,int kind,int leg){
            sections.add(new Section(id,parent,x,y,z,kind,leg,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static void centered(Build a,String m,int w,float y,int h,float z,int d){
        a.box(m,-.5f*w,y,z,w,h,d);
    }
    private static void side(Build a,int k,String m,float x,float y,float z,int w,int h,int d){
        a.box(m,k>0?x:-x-w,y,z,w,h,d);
    }
    private static void slab(Build a,int width,float z,int depth,float top,int h,String m){
        centered(a,m,width-5,top,2,z+.88f,depth-2);
        centered(a,m,width-2,top+1,3,z+.25f,depth-1);
        centered(a,m,width,top+3,h-4,z,depth);
        centered(a,m,width-3,top+h-1,2,z+.45f,depth-1);
    }
    private static void dorsalCover(Build a,int w,float z,int d,float top,int h,String m){
        centered(a,m,w-7,top,2,z+1.67f,d-3);
        centered(a,m,w-4,top+.72f,3,z+.83f,d-2);
        centered(a,m,w-1,top+2.19f,h-2,z+.38f,d-1);
        centered(a,m,w-6,top+2.9f,h-4,z-.09f,2);
        centered(a,m,w-5,top+3.38f,h-4,z+d-1.92f,2);
    }
    private static void hair(Build a,int s,float x,float y,float z,int n,int l,String m){
        float wx=.5f+(n%3)*.19f;
        x+=.053f*(float)Math.sin(n*2.4+.11*z);
        z+=.067f*(float)Math.cos(n+.79*x);
        // Tight root section, broad intermediate, and slightly displaced pointed-free ends.
        a.b(m,(s>0?x:-x-2),y,z,2,l,2,.20f+wx*.21f,.13f,.24f+(n%2)*.12f);
        a.b(m,(s>0?x+.47f:-x-2.47f),y+l-2.02f,z+.24f,2,3+(n%2),2,.38f+wx*.19f,.12f,.37f);
        if(n%4!=1)a.b("fineFur",(s>0?x+.88f:-x-1.88f),y+l-.22f+(n%2),z+.58f,1,2,1,.23f,.13f,.23f);
    }
    private static List<Section> build(){
        var o=new Build();
        slab(o,19,-17.10f,16,-12.19f,18,"furBody");
        slab(o,20,-5.65f,16,-11.82f,18,"furBody");
        slab(o,17,6.92f,16,-11.34f,17,"furBody");
        slab(o,14,17.36f,7,-10.61f,14,"furBody");
        // These are curved areas of a hard covering, not worn equipment and not detachable pieces.
        dorsalCover(o,22,-17.50f,10,-15.24f,10,"coverShoulder");
        dorsalCover(o,22,-6.57f,9,-14.01f,9,"coverSide");
        dorsalCover(o,21,3.37f,9,-13.31f,9,"coverSide");
        dorsalCover(o,19,13.39f,9,-12.92f,9,"coverRump");
        for(int s:new int[]{-1,1}){
            side(o,s,"coverShoulder",9.13f,-8.03f,-15.68f,3,8,7);
            side(o,s,"coverSide",9.18f,-7.12f,-5.6f,2,7,7);
            side(o,s,"coverSide",8.7f,-6.65f,4.21f,2,7,7);
            side(o,s,"coverRump",7.64f,-6.02f,14.06f,3,7,7);
            for(int band=0;band<5;band++){
                float z=new float[]{-17.01f,-7.76f,2.22f,12.29f,21.18f}[band];
                float x=new float[]{9.1f,9.42f,8.99f,8.42f,6.55f}[band];
                for(int i=0;i<6;i++){
                    float vx=x-.29f+.19f*(i%3),vy=-7.6f+1.79f*i-.64f*(band==0?1:0);
                    float vz=z+(i%2)*.36f-(i%3==0?.42f:0);
                    hair(o,s,vx,vy,vz,5*band+i,4+(i+band)%4,i%3==0?"seamFur":"longFur");
                }
                // Pale roots remain visible in the seam between the hard panels at the shoulder and back.
                if(band!=0&&band<4){
                    o.b("seamFur",s==1?1.78f:-9.78f,-13.1f+.55f*(band-1),z+.24f,8,3,2,.13f,.15f,.14f);
                    o.b("fineFur",s==1?4.58f:-8.58f,-13.55f+.42f*band,z+.13f,4,2,1,.11f,.15f,.11f);
                }
            }
            for(int i=0;i<12;i++)
                hair(o,s,7.0f+.11f*(i%4),3.42f-.23f*(i%3),-16.30f+3.18f*i,i+5,4+i%3,"longFur");
        }
        // Crystals reach across the clavicle, but their shallow facets stop at the seams.
        for(int s:new int[]{-1,1}){
            for(int j=0;j<4;j++){
                float z=new float[]{-16.5f,-6.11f,4.1f,13.79f}[j];
                float x=new float[]{6.28f,6.55f,6.12f,5.14f}[j];
                float y=new float[]{-15.39f,-14.19f,-13.51f,-13.06f}[j];
                side(o,s,"crown",x,y+.46f,z+1.69f,3,2,5);
                side(o,s,"cut",x+1.77f,y+2.14f,z+.87f,2,2,6-j%2);
                side(o,s,"cut",x+3.13f,y+4.07f,z+1.33f,1,3,5);
                side(o,s,"shellLip",x+3.41f,y+6.66f,z+2.11f,1,4,4);
                for(int i=0;i<=3;i++){
                    float u=x+3.37f-.14f*i;
                    hair(o,s,u,-5.02f+.51f*(i%3),z-.71f+.40f*i,8*j+i,8+(i+j)%4,"fineFur");
                }
            }
            for(int i=0;i<5;i++)hair(o,s,6.38f+.1f*i,1.56f,-16.92f+i*.96f,i,9+(i%3),"seamFur");
        }
        o.add("adult","",0,0,0,0,0);

        slab(o,17,-9.71f,13,-10.34f,13,"furBody");
        slab(o,18,-9.72f,11,-12.01f,7,"coverShoulder");
        for(int s:new int[]{-1,1})for(int n=0;n<5;n++)
            hair(o,s,7.05f+.16f*n,-6.71f+n*.96f,-8.67f+n*.25f,n+3,6+n%3,"seamFur");
        o.add("neck","adult",0,-2.72f,-14.58f,1,0);

        slab(o,15,-11.84f,13,-8.25f,13,"furBody");
        slab(o,15,-11.67f,12,-9.32f,8,"coverBrow");
        centered(o,"coverBrow",14,-7.54f,4,-13.67f,10);
        centered(o,"coverMuzzle",13,-4.88f,6,-16.90f,10);
        centered(o,"coverMuzzle",11,-4.37f,5,-18.72f,6);
        centered(o,"nose",8,-3.10f,2,-19.44f,3);
        centered(o,"chinFur",10,.41f,3,-17.94f,9);
        centered(o,"mouth",10,.30f,1,-18.36f,10);
        for(int s:new int[]{-1,1}){
            side(o,s,"coverBrow",5.79f,-6.64f,-13.78f,2,2,6);
            side(o,s,"eyeSocket",6.45f,-5.76f,-12.96f,2,3,3);
            o.b("iris",s>0?7.35f:-9.35f,-5.39f,-12.70f,2,2,3,.38f,.06f,.11f);
            o.b("pupil",s>0?8.26f:-9.26f,-5.25f,-12.58f,1,2,1,.03f,.27f,.03f);
            o.b("gleam",s>0?8.48f:-9.48f,-5.62f,-12.27f,1,1,1,.16f,.19f,.13f);
            side(o,s,"cut",6.08f,-6.88f,-12.94f,2,1,6);
            side(o,s,"crown",4.53f,-9.1f,-10.03f,2,1,5);
            side(o,s,"shellLip",6.19f,-2.75f,-12.67f,2,2,5);
            side(o,s,"nostril",1.62f,-2.91f,-19.84f,2,1,1);
            side(o,s,"nose",3.39f,-2.69f,-19.06f,1,2,2);
            side(o,s,"fineFur",4.18f,.91f,-17.96f,1,4,4);
            for(int n=0;n<7;n++)
                hair(o,s,5.0f+.27f*(n%3),-.13f+.18f*(n%2),-15.99f+n*1.47f,n,4+n%4,"chinFur");
        }
        o.add("head","neck",0,-1.7f,-4.56f,2,0);

        for(int i=0;i<4;i++){
            int s=(i%2==0)?-1:1;int w=i<2?9:10;
            slab(o,w,-5.14f,10,-4.57f,11,"coverLeg");
            centered(o,"furBody",w-1,3.77f,7,-3.88f,7);
            for(int k:new int[]{-1,1})for(int j=0;j<3;j++)
                hair(o,k,w*.37f-1.04f,4.15f+j*.81f,-3.62f+j*2.28f,j+3*i,3+j%2,"seamFur");
            o.add("upper"+i,"adult",s*(i<2?8.15f:7.40f),HIP,i<2?-12.2f:13.4f,3,i);
            slab(o,7,-3.21f,7,-2.46f,8,"coverLeg");
            centered(o,"furBody",6,3.92f,5,-3.07f,6);
            for(int k:new int[]{-1,1})for(int j=0;j<3;j++)
                hair(o,k,2.1f,2.11f+.32f*j,-2.86f+j*2.13f,j+i,4+j%2,"longFur");
            o.add("lower"+i,"upper"+i,0,UPPER,0,4,i);
            o.b("paw",-3.63f,-1.46f,-5.0f,7,4,7,.09f,.18f,.12f);
            o.b("pawBase",-3.13f,-.34f,-5.66f,6,3,7,.12f,.30f,.13f);
            o.b("pawBase",-2.86f,.36f,-6.21f,6,2,5,.20f,0,.13f);
            for(int k:new int[]{-1,1})hair(o,k,2.10f,-3.40f,-1.72f,i,3,"chinFur");
            for(int k=0;k<3;k++)o.b("toe",-3.2f+k*2.13f,.03f,-6.51f+.29f*Math.abs(k-1),2,2,3,.11f,.08f,0);
            o.add("paw"+i,"lower"+i,0,LOWER,0,5,i);
        }
        return List.copyOf(o.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static double phase(float age){double q=Float.isFinite(age)?(double)age/CYCLE:0.;return q-Math.floor(q);}
    private static double ph(double x,int i){double[] s={0.,.5,.70,.20};x+=s[i];return x-Math.floor(x);}
    public static double lift(double x,int i){
        double f=ph(x,i),u=Math.max(0,Math.min(1,(f-.45)/.27));
        return (u==0||u==1)?0.:2.76*Math.pow(Math.sin(Math.PI*u),2);
    }
    private static double[] step(double f,int i,double stride,double crouch){
        double z=3.48*stride*Math.sin(2*Math.PI*ph(f,i));
        double y=FLOOR-SOLE-HIP-lift(f,i)*stride-crouch;
        double b=Math.acos(Math.max(-1,Math.min(1,(y*y+z*z-UPPER*UPPER-LOWER*LOWER)/(2*UPPER*LOWER))));
        if(i<2)b=-b;
        double a=Math.atan2(z,y)-Math.atan2(LOWER*Math.sin(b),UPPER+LOWER*Math.cos(b));
        return new double[]{a,b,-(a+b)};
    }
    public static Pose pose(Section s,float age,float stride,float sun,float calm,float caution){
        double f=phase(age),t=f*2*Math.PI;
        double crouch=.59*calm+1.56*caution;
        int k=s.kind();
        float x=s.x,y=s.y,z=s.z,pitch=0,yaw=0,roll=0;
        if(k==0)y+=(float)crouch-FLOOR;
        if(k==1){
            pitch=(float)(.031*Math.cos(t+.12)-.177*sun+.156*calm+.17*caution);
            yaw=(float)(.033*Math.sin(t));
        }
        if(k==2){
            pitch=(float)(.046*Math.sin(t-.3)-.131*sun+.131*calm+.13*caution);
            yaw=(float)(.03*Math.sin(t+.64)+.116*caution);
            roll=(float)(.021*Math.cos(t-.1)+.048*calm);
        }
        if(k>=3&&k<=5)pitch=(float)step(f,s.leg(),stride,crouch)[k-3];
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
