package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Pale-striped woodland arachnid; substrate Y=0 and forward -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SilkbindSpiderGeometry {
    private SilkbindSpiderGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="silkbind_spider";
    public static final float SCALE=.205f;
    public static final int CYCLE=40;
    public static final float SILK_INSET=.27f; // One mapped texel per face, narrower visual mesh.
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
    private static List<Section> build(){
        var a=new Builder();
        a.box("carapace",-5.75f,-3.85f,-7.2f,12,7,12);
        a.box("carapace",-4.6f,-4.76f,-6.18f,9,3,10);
        a.box("under",-4.5f,1.25f,-6.64f,9,4,10);
        a.box("neck",-3.55f,-2.55f,3.26f,7,5,6);
        a.box("visor",-4.75f,-2.8f,-9.0f,10,4,5);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_bank",1.15f,-2.38f,-9.37f,4,3,3);
            a.pair(s,"lens",1.27f,-2.02f,-9.72f,2,2,2);
            a.pair(s,"lens",3.51f,-1.6f,-9.61f,1,1,2);
            a.pair(s,"lens",2.55f,-3.45f,-8.89f,2,2,2);
            a.pair(s,"palp",2.45f,1.16f,-10.89f,2,2,4);
            a.pair(s,"ring",4.55f,-.61f,-6.97f,2,3,10);
        }
        a.finish("body","",0,-10.5f,0,0);
        a.box("abdomen",-6.64f,-4.75f,-1.65f,13,10,17);
        a.box("abdomen",-5.71f,-5.95f,.84f,11,4,12);
        a.box("abdomen",-5.85f,-3.65f,12.15f,12,8,6);
        a.box("abdomen",-4.34f,-2.96f,16.2f,9,6,4);
        a.box("saddle",-4.32f,-6.68f,2.15f,9,4,9);
        a.box("under",-5.51f,2.73f,2.14f,11,4,13);
        a.box("tailcap",-2.62f,-1.73f,18.16f,5,3,3);
        for(int s:new int[]{-1,1}){
            a.pair(s,"rim",5.17f,-2.9f,1.4f,2,6,12);
            a.pair(s,"rim",4.63f,-1.49f,11.46f,2,5,6);
        }
        a.finish("abdomen","body",0,-1.31f,5.64f,0);

        for(int s:new int[]{-1,1})for(int i=0;i<4;i++){
            String id="leg_"+(s<0?"n":"p")+i;
            int span=9+i%3;
            a.pair(s,"ring",-.91f,-1.4f,-1.5f,3,3,3);
            a.pair(s,"leg",1.64f,-1.1f,-1.01f,span-1,2,2);
            a.pair(s,"leg",span-.34f,-.62f,-.79f,2,2,2);
            a.finish(id,"body",s*(i==3?5.3f:5.5f),-.51f,i*3.16f-6.2f,s);
            a.pair(s,"patella",-.71f,-1.1f,-1.16f,3,3,2);
            a.pair(s,"shin",1.9f,-.87f,-.76f,6+i%2,2,2);
            a.pair(s,"tip",7.65f+i%2,-.59f,-.48f,3,1,1);
            a.finish(id+"_knee",id,s*(span+.81f),.44f,0,s);
            a.pair(s,"foot",-.63f,-.55f,-.48f,4,1,1);
            a.pair(s,"foot",2.72f,-.31f,-.47f,2,1,1);
            a.finish(id+"_foot",id+"_knee",s*(10.08f+i%2),.33f,0,s);
        }
        a.box("silk",-.49f,-27.9f,-.46f,1,28,1);
        a.finish("strand","leg_n0_foot",-3.91f,.07f,.01f,-1);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static final float[] FANS={1.06f,.46f,-.29f,-.87f};
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    /** Visual pose only; no web, gravity or physics hooks. */
    public static Pose pose(Section s,float age,float walk,float low,float grip,boolean strand){
        float q=unit(low),h=unit(grip),w=unit(walk)*(1-h)*(1-.53f*q);
        float t=(float)(age*2*Math.PI/CYCLE);
        float x=s.x,y=s.y,z=s.z,p=0,j=0,k=0;
        boolean show=true;
        switch(s.id){
            case "body" -> {p=.32f*h+.057f*w*(float)Math.sin(t);k=.043f*w*(float)Math.cos(t)+.09f*h*(float)Math.sin(t*.5);}
            case "abdomen" -> {p=-.045f*q-.23f*h+.045f*w*(float)Math.sin(t-.41);k=-.04f*w*(float)Math.cos(t);}
            case "strand" -> {
                show=strand&&h>.60f;
                if(show){
                    // Counterrotate the parent pose so the strand rises from the grasp.
                    double[] m={1,0,0,0,0,1,0,0,0,0,1,0};
                    for(String name:List.of("body","leg_n0","leg_n0_knee","leg_n0_foot")){
                        for(var a:SECTIONS)if(a.id.equals(name)){m=combine(m, matrix(pose(a,age,walk,low,grip,false)));break;}
                    }
                    p=(float)Math.atan2(m[6],m[10]);
                    j=(float)Math.asin(Math.max(-1,Math.min(1,-m[2])));
                    k=(float)Math.atan2(m[1],m[0]);
                }
            }
            default -> {
                int i=s.id.charAt(5)-'0';
                float q0=(float)Math.sin(t+(i%2==0?0:Math.PI)+(s.side<0?0:Math.PI));
                float lift=Math.max(0,q0)*w;
                float reach=i==0?h*(s.side<0?1:.78f):i==1?h*.34f:0;
                if(s.id.endsWith("_knee")){
                    k=s.side*(1.35f-.34f*q-1.12f*reach+.16f*h*(1-reach)-.13f*lift);
                    j=.06f*s.side*w*q0;
                }else if(s.id.endsWith("_foot")){
                    k=s.side*(.14f-.31f*reach);
                    j=.08f*s.side*h;
                }else{
                    j=s.side*(FANS[i]+.14f*w*q0+.12f*reach);
                    k=s.side*(-.48f-.17f*q-.57f*reach+.16f*h*(1-reach));
                    y-=1.03f*lift;
                    x-=s.side*.22f*q;
                }
            }
        }
        return new Pose(x,y,z,p,j,k,show);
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
    /** Root translation for visual ground contact, faded out into suspended poses. */
    public static float groundOffset(float age,float walk,float low,float grip){
        var parent=new java.util.HashMap<String,double[]>();
        parent.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            if(s.id.equals("strand"))continue;
            var a=combine(parent.get(s.parent),matrix(pose(s,age,walk,low,grip,false)));
            parent.put(s.id,a);
            for(var b:s.boxes)bottom=Math.max(bottom,a[7]+a[4]*(b.x+(a[4]>0?b.w:0))+a[5]*(b.y+(a[5]>0?b.h:0))+a[6]*(b.z+(a[6]>0?b.d:0)));
        }
        return (float)-bottom*(1-unit(grip));
    }
}
