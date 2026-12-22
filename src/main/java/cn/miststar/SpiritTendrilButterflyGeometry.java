package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Wing sheets form from nested soft tendrils; +Y down, -Z forward. Model pixels before SCALE. */
public final class SpiritTendrilButterflyGeometry {
    private SpiritTendrilButterflyGeometry() {}
    public static final String ID="spirit_tendril_butterfly";
    public static final int ATLAS=256, CYCLE=48;
    public static final float SCALE=.48f;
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
    public static final int RIBS=7, LINKS=5;
    private static final int[] SPANS={17,23,20,13,18,16,11};
    private static final float[] CURL={.47f,.51f,.54f,.58f,.63f,.69f,.76f};
    private static final float[] ROOT_Z={-10.1f,-7.01f,-4.05f,-1.15f,1.73f,4.72f,7.66f};
    private static void strip(Build a,int sign,String mat,float start,float y,float z,int w,int h,int d){
        a.box(mat,sign<0?-start-w:start,y,z,w,h,d);
    }
    private static int span(int row,int link){return SPANS[row]/LINKS+(link<SPANS[row]%LINKS?1:0);}
    private static List<Section> build(){
        var a=new Build();
        a.box("body",-2.19f,-2.12f,-5.98f,4,4,9);
        a.box("collar",-1.57f,-1.83f,-6.76f,3,3,3);
        a.box("body",-1.62f,-1.63f,2.13f,3,3,6);
        a.box("shell",-1.28f,-1.18f,7.17f,2,2,3);
        a.box("shell",-1.23f,-1.17f,-4.29f,2,2,9);
        a.box("brow",-1.43f,-1.9f,-5.97f,3,2,3);
        a.box("eye",-2.37f,-.84f,-6.13f,1,2,1);
        a.box("eye",1.22f,-.90f,-6.05f,1,2,1);
        a.finish("body","",0,0,0,-1);
        for(int side:new int[]{-1,1}){
            String tag=side<0?"n":"p";
            strip(a,side,"feel",-.36f,-1.3f,-1.86f,1,2,2);
            strip(a,side,"feel",-.08f,-2.04f,-3.30f,1,1,2);
            strip(a,side,"feel",.45f,-2.33f,-4.11f,1,1,1);
            a.finish("feel"+tag,"body",side*.95f,-.52f,-6.05f,side);
            for(int i=0;i<3;i++){
                strip(a,side,"leg",-.23f,-.43f,-.41f,2,1,1);
                strip(a,side,"leg",.84f,.21f,-.21f,1,2,1);
                strip(a,side,"foot",.59f,1.83f,.61f,1,1,1);
                a.finish("leg"+i+tag,"body",side*1.32f,1.01f,-4.32f+i*2.41f,side);
            }
            for(int row=0;row<RIBS;row++){
                for(int link=0;link<LINKS;link++){
                    int len=span(row,link);
                    // Membranous curves align edge-to-edge. Each real hinge keeps the same mapped sheet.
                    float bend=(row==0?-.81f:row==1?-.92f:row==2?-.61f:row==3?-.21f:row==4?.23f:row==5?.31f:.45f)*link;
                    int d=(row==3&&link==4)?2:row<=2||row==4?4:3;
                    String m="ribbon"+row;
                    strip(a,side,m,-.19f,-.51f,bend,len,1,d);
                    // Slight overlap over each pivot keeps the curled sheet visibly continuous.
                    strip(a,side,"ribbonJoin"+row,-.79f,-.49f,bend+.91f,2,1,1);
                    String p="fan"+tag+row+"_";
                    int ix=(side<0?0:1)*RIBS*LINKS+row*LINKS+link;
                    a.finish(p+link,link==0?"body":p+(link-1),link==0?side*1.18f:side*(span(row,link-1)-.24f),
                        link==0?-.82f+row*.027f:0,link==0?ROOT_Z[row]:0,ix);
                }
            }
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static float insetY(String material){
        return material.startsWith("ribbonJoin")?.385f:material.startsWith("ribbon")?.424f:0;
    }
    public static boolean isGlow(Box b){return b.material().startsWith("ribbon")&&!b.material().startsWith("ribbonJoin");}
    public static final float OVERLAY_INFLATE=.004f;
    static double unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    public static double ease(float v){double q=unit(v);return q*q*(3-2*q);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    /** Same shape list in both states. Stage the curl, expansion or settled stance without moving the entity. */
    public static Pose pose(Section s,float age,float opening,float flight,float settle){
        double v=ease(opening),land=unit(settle),f=unit(flight)*(1-land);
        double t=f==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        float px=s.x,py=s.y,pz=s.z,rx=0,ry=0,rz=0;
        String id=s.id;
        if(id.equals("body")){
            py=(float)(-.4*f*Math.cos(t)+.38*land);
            rx=(float)(.034*f*Math.sin(t)-.072*land);
        } else if(id.startsWith("fan")){
            int i=s.index,side=i>=RIBS*LINKS?1:-1,row=(i/LINKS)%RIBS,link=i%LINKS;
            if(link==0){
                px=(float)(side*mix(1.11+row*.07,1.31,v));
                py=(float)mix(-.34+(row-3)*.15*side,s.y,v);
                pz=(float)mix((row-3)*.94+.33*side,s.z,v);
                double open=.05+.23*land+(.52-.13*land)*f*Math.sin(t+.09*row);
                rz=(float)(side*mix(-CURL[row]+(side<0?.16:0),open,v));
                ry=(float)(side*mix(.07*Math.sin(row),.009*(row-3),v));
                rx=(float)(.07*(1-v)*Math.sin(row+.4*side)+.017*v*f*Math.cos(t));
            } else {
                rz=(float)(side*mix(-1.34-.012*row+.08*Math.cos(link),.012*(row-3)*f*Math.cos(t),v));
                ry=(float)(.043*(1-v)*Math.sin(row+.61*link));
            }
        } else if(id.startsWith("leg")){
            rz=(float)(s.index*mix(.19,-.24,land));
            ry=(float)(-.25*s.index*(1-land));
            rx=(float)(mix(.66,-.2,land)+f*.06*Math.sin(t+s.z));
        } else if(id.startsWith("feel")){
            ry=(float)(-s.index*mix(-.09,.24,v));
            rx=(float)mix(.47,.1+.08*f*Math.sin(t+s.index),v);
        }
        return new Pose(px,py,pz,rx,ry,rz,true);
    }
}
