package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Oblong turtle with an uneven keratin shell margin. Forward is -Z, Y down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class GildedCrownTurtleGeometry {
    private GildedCrownTurtleGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="gilded_crown_turtle";
    public static final float SCALE=.55f;
    public static final int CYCLE=44;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Builder {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String material,float x,float y,float z,int w,int h,int d) {
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;
                for(int j=q;j<=q+du;j++) t=Math.max(t,sky[j]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int k=u;k<=u+du;k++) sky[k]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            parts.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        void pair(int side,String m,float inner,float y,float z,int w,int h,int d){
            box(m,side<0?-inner-w:inner,y,z,w,h,d);
        }
    }
    private static void ellipse(Builder a,String material,float y,int high,double rx,double rz,double zo){
        int n=44;boolean[][] available=new boolean[n][n];
        for(int z=0;z<n;z++)for(int x=0;x<n;x++){
            double X=x-n/2+.5,Z=z-n/2+.5-zo;
            double t=Math.atan2(Z/rz,X/rx);
            available[z][x]=Math.hypot(X/rx,Z/rz)<1+.033*Math.sin(t*4)+.016*Math.cos(t*3+.6);
        }
        while(true){
            int ba=0,bx=0,bz=0,bw=0,bd=0;
            for(int z=0;z<n;z++)for(int x=0;x<n;x++)if(available[z][x]){
                int row=n-x;
                for(int i=z;i<n&&available[i][x];i++){
                    int sz=0;while(sz<row&&available[i][x+sz])sz++;
                    row=Math.min(row,sz);int d=i-z+1;
                    if(d*row>ba){ba=d*row;bx=x;bz=z;bw=row;bd=d;}
                }
            }
            if(ba==0)break;
            a.box(material,bx-n/2,y,bz-n/2,bw,high,bd);
            for(int i=0;i<bd;i++)for(int j=0;j<bw;j++)available[bz+i][bx+j]=false;
        }
    }
    private static final double[] POINTS={-.08,.31,.67,1.07,1.51,1.89,2.34,2.77,3.02,3.46,3.92,4.15,4.68,5.21,5.46,5.83};
    private static final int[] RISE={4,6,3,5,2,4,6,3,5,4,2,5,3,6,3,4};
    private static List<Section> build(){
        var a=new Builder();
        ellipse(a,"plastron",2.26f,4,11.5,15.74,.64);
        ellipse(a,"under_rim",.20f,3,14.38,17.46,.48);
        ellipse(a,"rim",-1.23f,2,14.68,18.24,.44);
        ellipse(a,"carapace",-4.12f,4,13.63,17.52,.68);
        ellipse(a,"carapace",-6.98f,3,11.37,15.32,.45);
        ellipse(a,"scute",-8.68f,2,8.37,12.15,.19);
        ellipse(a,"scute",-9.56f,2,5.45,8.93,-.18);
        // Each asymmetrical keratin lip is physically rooted into the integral carapace edge.
        // There is no separate crown ModelPart and nothing is placed on the head.
        for(int i=0;i<POINTS.length;i++){
            double th=POINTS[i],x=13.10*Math.cos(th),z=(16.42+.26*Math.sin(i))*Math.sin(th)+.42;
            int rise=RISE[i],w=3+i%3,d=3+(i*3%5)/2;
            a.box("crown_root",(float)x-w*.5f,-1.65f-rise*.39f,(float)z-d*.5f,w,3+(rise/3),d);
            float dx=(float)Math.cos(th),dz=(float)Math.sin(th);
            int tw=Math.max(1,w-2),td=Math.max(1,d-1);
            a.box("crown_face",(float)x+dx*.34f-tw*.5f,-.84f-rise,(float)z+dz*.29f-td*.5f,tw,rise,td);
            if(rise>=5)
                a.box("crown_tip",(float)x+dx*.45f-tw*.33f,-1.48f-rise,(float)z+dz*.37f-td*.32f,
                    1+(i%4==3?1:0),2,1+(i%3==1?1:0));
        }
        a.finish("body","",0,-.55f,0,0);
        a.box("neck",-3.41f,-2.37f,-5.6f,7,6,9);
        a.box("neck",-2.71f,-3.15f,-7.4f,5,5,5);
        a.box("throat",-2.65f,1.49f,-6.99f,5,3,7);
        a.finish("neck","body",0,1.98f,-13.65f,0);
        a.box("head",-3.66f,-2.46f,-4.89f,7,5,7);
        a.box("head",-2.88f,-3.37f,-4.21f,6,3,6);
        a.box("beak",-2.94f,-1.02f,-6.43f,6,3,4);
        a.box("beak",-2.16f,-.71f,-7.22f,4,2,2);
        a.box("jaw",-2.41f,.61f,-5.62f,5,2,6);
        a.box("throat",-2.67f,1.31f,-4.64f,5,2,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_rim",2.91f,-2.19f,-4.8f,1,2,3);
            a.pair(s,"eye",3.61f,-1.68f,-4.54f,1,1,2);
            a.pair(s,"nares",1.87f,-1.02f,-6.63f,1,1,1);
        }
        a.finish("head","neck",0,-.18f,-5.27f,0);
        for(int s:new int[]{-1,1}){
            for(boolean front:new boolean[]{true,false}){
                String id=(front?"fore_":"hind_")+(s<0?"n":"p");
                a.pair(s,"limb",-.51f,-1.50f,-3.11f,6,4,front?7:6);
                a.pair(s,"limb",4.36f,-.96f,-2.32f,front?6:5,3,front?6:5);
                a.finish(id,"body",s*(front?10.58f:9.69f),1.3f,front?-9.3f:10.38f,s);
                a.pair(s,"paddle",-1.01f,-.62f,-2.83f,6,2,front?7:6);
                a.pair(s,"paddle",3.71f,-.42f,-2.13f,front?5:4,2,front?6:5);
                a.pair(s,"paddle_edge",front?6.79f:6.08f,-.40f,-1.51f,3,1,front?5:4);
                a.pair(s,"paddle_edge",front?8.34f:7.94f,-.37f,.03f,2,1,3);
                a.finish(id+"_paddle",id,s*(front?8.85f:7.99f),.37f,.31f,s);
            }
        }
        a.box("tail",-1.72f,-.81f,-1.28f,3,2,5);
        a.box("tail",-.86f,-.47f,2.43f,2,1,4);
        a.finish("tail","body",0,2.76f,15.47f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    private static float sin(float v){return (float)Math.sin(v);}
    private static float cos(float v){return (float)Math.cos(v);}
    /** Visual stroke blend with diagonal phase pairing. No rider, payload, shore behavior, or AI. */
    public static Pose pose(Section s,float age,float swim){ return pose(s,age,swim,0); }
    public static Pose pose(Section s,float age,float swim,float tuck){
        float fold=unit(tuck),a=unit(swim)*(1-.64f*fold),t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0,k=s.side;
        switch(s.id){
          case "body"->{p=.052f*a*cos(2*t);r=.042f*a*sin(t);y-=.24f*a*cos(2*t);}
          case "neck"->{p=-.083f-.044f*a*cos(t);j=.050f*a*sin(t*.5f);}
          case "head"->{p=.087f-.039f*a*cos(2*t);}
          case "tail"->{j=.195f*a*sin(t-.83f);p=-.033f*a*cos(t);}
          default->{
            boolean front=s.id.startsWith("fore_"),tip=s.id.endsWith("_paddle");
            float q=t+(s.side<0?0:(float)Math.PI)+(front?0:(float)Math.PI+.22f);
            float drive=sin(q),back=cos(q);
            if(tip){
                j=k*((front?-.19f:.26f)+a*.30f*drive);
                p=.078f*a*drive;
                r=k*(.043f+.36f*a*Math.max(0,back));
            } else {
                j=k*((front?.78f:-.69f)+a*(front?.46f:.38f)*drive);
                r=k*(.26f+.27f*a*back);
                p=.082f*a*drive;
                r+=k*.54f*fold;
                j+=k*(front?.23f:-.23f)*fold;
            }
          }
        }
        return new Pose(x,y,z,p,j,r,true);
    }
    public static double[] matrix(Pose p){
        double c=Math.cos(p.pitch),a=Math.sin(p.pitch),d=Math.cos(p.yaw),b=Math.sin(p.yaw),f=Math.cos(p.roll),g=Math.sin(p.roll);
        return new double[]{f*d,f*b*a-g*c,f*b*c+g*a,p.x, g*d,g*b*a+f*c,g*b*c-f*a,p.y, -b,d*a,d*c,p.z};
    }
    public static double[] combine(double[] a,double[] b){
        double[] n=new double[12];
        for(int i=0;i<3;i++)for(int j=0;j<4;j++){
            int h=i*4;n[h+j]=a[h]*b[j]+a[h+1]*b[4+j]+a[h+2]*b[8+j]+(j==3?a[h+3]:0);
        }
        return n;
    }
}
