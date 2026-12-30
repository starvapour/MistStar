package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Two separate long-bodied green serpents. Forward is -Z; Y down; each tubular mesh belongs to its own chain. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class TwinSawSerpentGeometry {
    private TwinSawSerpentGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="twin_saw_serpent";
    public static final float SCALE=.38f;
    public static final int CYCLE=36;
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
    public static final int TUBE_U_A=15,TUBE_U_B=139,TUBE_V=162,TUBE_W=80,TUBE_H=82;
    public static final double LENGTH=65;
    private static final double[][] RING={{.54,-1},{1,-.48},{1,.47},{.56,1},{-.56,1},{-1,.47},{-1,-.48},{-.54,-1}};
    private static final double[] STATIONS={0,.65,1.45,2.65,4.13,5.90,7.80,10.20,12.60,15.00,17.35,19.70,22.05,
      24.4,26.75,29.1,31.45,33.8,36.15,38.5,40.85,43.2,45.55,47.9,50.25,52.6,54.95,57.3,59.6,61.85,63.55,65};
    public record Sample(double x,double y,double z){}
    public record Joint(int serpent,int index,int parent,double s,Sample center,float pitch,float yaw,double radiusX,double radiusY){}
    public record Vertex(double x,double y,double z,float u,float v){}
    public record Quad(int serpent,Vertex a,Vertex b,Vertex c,Vertex d){}
    private static double unit(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static double time(float age){return Float.isFinite(age)?age*2*Math.PI/CYCLE:0;}
    private static int sid(Section s){return s.side;}
    private static int n(String id){return Integer.parseInt(id,id.lastIndexOf('_')+1,id.length(),10);}
    public static String root(int side){return side<0?"serpent_a":"serpent_b";}
    private static List<Section> build(){
        var a=new Builder();
        for(int side:new int[]{-1,1}){
            String tag=root(side);
            a.finish(tag,"",0,0,0,side);
            for(int j=4;j<=28;j++){
                double[] r=radius(STATIONS[j]);
                String mat=j%3==0?"ridge_shade":"ridge";
                a.box(mat,j>=23?-.42f:-.71f,-(float)r[1]-.63f,-.58f,j>=23?1:2,1,2);
                a.box(j%4==0?"ridge_shade":"ridge_tip",-.33f,-(float)r[1]-1.46f,-.69f,1,1,1);
                if(j%4==1||j%5==2)
                    a.box("ridge",.33f,-(float)r[1]-.47f,.25f,1,1,1);
                a.finish(tag+"_crest_"+j,tag,0,0,0,side);
            }
            for(int k:new int[]{-1,1}){
                a.pair(k,"eye_rim",1.16f,-1.18f,-.70f,1,1,2);
                a.pair(k,"eye",1.34f,-1.01f,-.49f,1,1,1);
            }
            a.box("snout_mark",-.85f,-.48f,-2.45f,2,1,1);
            a.finish(tag+"_face",tag,0,0,0,side);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    /** Treat both bodies as separate chains even when they follow a common braided axis. */
    public static List<Joint> skeleton(int side,float age,float weave){
        if(Math.abs(side)!=1)throw new IllegalArgumentException("expected an individual side");
        var out=new ArrayList<Joint>(STATIONS.length);
        for(int j=0;j<STATIONS.length;j++)out.add(joint(side,j,age,weave));
        return List.copyOf(out);
    }
    private static double[] radius(double s){
        double x,y;
        if(s<1.6){x=.74+.84*(Math.max(0,s)/1.6);y=.60+.60*(Math.max(0,s)/1.6);}
        else if(s<4.3){x=1.96;y=1.43;}
        else if(s<7.0){x=1.76;y=1.28;}
        else if(s<42){x=2.01+.045*Math.sin(.15*s);y=1.77+.072*Math.sin(.17*s);}
        else {double m=Math.max(0,Math.min(1,(LENGTH-s)/(LENGTH-42)));x=.28+1.75*m;y=.26+1.45*m;}
        return new double[]{x,y};
    }
    // A separate entity is centered on its own spine. Negative weave raises the head,
    // positive weave bends the centerline into a loose coil for gripping or resting.
    private static Sample center(int side,double s,float age,float weave){
        double t=time(age)+(side>0?Math.PI:0),w=unit(weave),raise=unit(-weave);
        double z=s-LENGTH*.5,head=Math.max(0,1-s/22);
        double swing=(3.16*Math.sin(.156*z-.52*t)+.81*Math.sin(.237*z+.3*Math.cos(t*.5)))*(1-.7*w);
        double angle=.083*w*z;
        double along=w>.0001?Math.sin(angle)/(.083*w):z;
        double across=w>.0001?(Math.cos(angle)-1)/(.083*w)+w*10:0;
        double y=-2.08+.15*Math.cos(.14*z+.31*Math.sin(t))-.66*head-12*raise*head*head
                -w*head*2.8;
        return new Sample(swing+side*across,y,along+raise*head*head*5.6);
    }
    private static Joint joint(int side,int i,float age,float weave){
        double s=STATIONS[i];
        var a=center(side,s-.025,age,weave);var b=center(side,s+.025,age,weave);
        double x=b.x-a.x,y=b.y-a.y,z=b.z-a.z,dist=Math.sqrt(x*x+y*y+z*z);
        var r=radius(s);
        return new Joint(side,i,i-1,s,center(side,s,age,weave),(float)-Math.asin(y/dist),(float)Math.atan2(x,z),r[0],r[1]);
    }
    public static Pose pose(Section s,float age,float weave){
        if(s.parent.isEmpty())return new Pose(0,0,0,0,0,0,true);
        return pose(joint(sid(s),s.id.endsWith("_face")?3:n(s.id),age,weave));
    }
    static Pose pose(Section s,List<Joint> chain){
        if(s.parent.isEmpty())return new Pose(0,0,0,0,0,0,true);
        return pose(chain.get(s.id.endsWith("_face")?3:n(s.id)));
    }
    private static Pose pose(Joint j){
        return new Pose((float)j.center.x,(float)j.center.y,(float)j.center.z,j.pitch,j.yaw,0,true);
    }
    // 两相邻截面共用环上的点，贴图接缝和端盖仍使用各自的 UV
    private static void ring(Joint j,Vertex[] out,Vertex cap){
        double ct=Math.cos(j.yaw),st=Math.sin(j.yaw),cp=Math.cos(j.pitch),sp=Math.sin(j.pitch);
        int start=j.serpent<0?TUBE_U_A:TUBE_U_B;
        float v=(TUBE_V+.5f+(float)(j.s/LENGTH)*(TUBE_H-1))/ATLAS;
        for(int i=0;i<out.length;i++){
            var xy=RING[i%RING.length];
            double x=xy[0]*j.radiusX,y=xy[1]*j.radiusY;
            float u=cap==null?(start+.5f+i*(TUBE_W-1)/8f)/ATLAS:cap.u;
            out[i]=new Vertex(j.center.x+x*ct+y*st*sp,j.center.y+y*cp,
                    j.center.z-x*st+y*ct*sp,u,v);
        }
    }
    private static Vertex capCenter(Joint j){
        return new Vertex(j.center.x,j.center.y,j.center.z,
            ((j.serpent<0?TUBE_U_A:TUBE_U_B)+4.5f)/ATLAS,
            (TUBE_V+.5f+(float)(j.s/LENGTH)*(TUBE_H-1))/ATLAS);
    }
    /** Each loft connects successive joints of one individual only, continuously even when curled. */
    public static List<Quad> tube(int side,float age,float weave){
        var out=new ArrayList<Quad>();
        tube(skeleton(side,age,weave),(a,b,c,d)->out.add(new Quad(side,a,b,c,d)));
        return List.copyOf(out);
    }

    interface Faces { void quad(Vertex a,Vertex b,Vertex c,Vertex d); }

    static void tube(List<Joint> chain,Faces out){
        var a=new Vertex[RING.length+1];
        var b=new Vertex[RING.length+1];
        ring(chain.getFirst(),a,null);
        for(int i=1;i<chain.size();i++){
            ring(chain.get(i),b,null);
            for(int k=0;k<RING.length;k++) out.quad(a[k],a[k+1],b[k+1],b[k]);
            var previous=a;a=b;b=previous;
        }
        var head=capCenter(chain.getFirst());
        var tail=capCenter(chain.getLast());
        ring(chain.getFirst(),a,head);
        ring(chain.getLast(),b,tail);
        for(int k=0;k<RING.length;k++){
            out.quad(head,a[k+1],a[k],a[k]);
            out.quad(tail,b[k],b[k+1],b[k+1]);
        }
    }
}
