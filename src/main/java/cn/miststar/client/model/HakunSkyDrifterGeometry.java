package cn.miststar.client.model;
import java.util.*;

/** Standalone inspection mesh. Unit = 1/16 block. +Y up, -X forward. Phase measured in turns. */
public final class HakunSkyDrifterGeometry {
    private HakunSkyDrifterGeometry(){}
    public static final int ATLAS=256;
    public enum Pose { STRAIGHT, HOVER, CLOUD_TURN, TOWER }
    public record V(double x,double y,double z) {
        V move(double a,double b,double c){return new V(x+a,y+b,z+c);}
        V roll(double a,double p){return new V(x,y*Math.cos(a)-(z-p)*Math.sin(a),p+y*Math.sin(a)+(z-p)*Math.cos(a));}
        V yaw(double a,double p){return new V(p+(x-p)*Math.cos(a)-z*Math.sin(a),y,(x-p)*Math.sin(a)+z*Math.cos(a));}
        V tilt(double a,double p,double q){return new V(p+(x-p)*Math.cos(a)-(y-q)*Math.sin(a),q+(x-p)*Math.sin(a)+(y-q)*Math.cos(a),z);}
    }
    public record Face(String name,int side,int u,int v,int w,int h,V a,V b,V c,V d){}
    private record Part(String name,double x,double y,double z,double l,double h,double w,double tilt,int fin,int joint){}
    private static final List<Part> PARTS=parts();
    private static List<Part> parts(){
        List<Part> m=new ArrayList<>();
        m.add(new Part("trunk",-6,0,0,19,8,8,0,0,0));
        m.add(new Part("mantle",-6,.2,0,14,9,6,0,0,0));
        m.add(new Part("taper",7,.2,0,10,6.5,6.5,0,0,0));
        m.add(new Part("stem",15,.4,0,8,4.8,4.6,0,0,1));
        m.add(new Part("whip",21,.6,0,7,3,3,0,0,2));
        m.add(new Part("tip",25,.8,0,5,1.8,1.8,0,0,3));
        m.add(new Part("skull",-17,0,0,6,7.5,7.5,0,0,0));
        m.add(new Part("snout",-22,1.85,0,8,2.9,6.5,0,0,0));
        m.add(new Part("chin",-21.7,-2.75,0,7.6,1.6,6.15,-.035,0,0));
        m.add(new Part("gape",-22.3,-.75,0,5.5,2.7,4.8,0,0,0));
        for(int s:new int[]{-1,1}){
            m.add(new Part("brow"+s,-19.55,2.55,s*3.53,4.6,1.25,.9,.27,0,0));
            m.add(new Part("iris"+s,-19.15,1.55,s*3.75,2.25,1.15,.32,.255,0,0));
            m.add(new Part("pupil"+s,-19.57,1.47,s*3.94,.53,.99,.19,.255,0,0));
            m.add(new Part("socket"+s,-10,.02,s*4.1,5,1.75,1.6,-.12,0,0));
            m.add(new Part("fin"+s,-9,0,s*5.6,5,.8,3.2,0,s,0));
            m.add(new Part("winglet"+s,-7.45,0,s*7.78,3.8,.62,1.7,0,s,0));
            for(int i=0;i<4;i++){
                double x=-25.22+i*1.47, l=i==0?1.9:1.17;
                m.add(new Part("fang"+s+"_"+i,x,.62-l*.5,s*2.68,.75,l,.65,.15,0,0));
                m.add(new Part("point"+s+"_"+i,x+.16,.66-l,s*2.68,.37,.68,.43,.15,0,0));
                m.add(new Part("tooth"+s+"_"+i,x+.73,-1.7,s*2.61,.59,1.13,.59,-.12,0,0));
            }
        }
        return List.copyOf(m);
    }
    private static final int[][] SIDES={{2,3,1,0},{7,6,4,5},{6,2,0,4},{3,7,5,1},{6,7,3,2},{0,1,5,4}};
    public static List<Face> mesh(Pose pose,double turns){
        double t=turns*2*Math.PI;
        double amp=switch(pose){case STRAIGHT->0;case HOVER->.48;case TOWER->.126;case CLOUD_TURN->1;};
        double wave=pose==Pose.TOWER?t*6:t;
        double bank=pose==Pose.CLOUD_TURN?.31+.124*Math.sin(t):0;
        double lift=switch(pose){case HOVER->1.1*Math.sin(t);case CLOUD_TURN->2*Math.sin(t);default->0;};
        var faces=new ArrayList<Face>();
        int u=1,v=1,row=0;
        for(Part b:PARTS){
            V[] p=new V[8];
            for(int i=0;i<8;i++){
                V a=new V(b.x+((i&1)-.5)*b.l,b.y+(((i>>1)&1)-.5)*b.h,b.z+(((i>>2)&1)-.5)*b.w)
                    .tilt(b.tilt,b.x,b.y);
                if(b.fin!=0) a=a.roll(amp*(.43*Math.sin(wave)*b.fin+.19),4.2*b.fin);
                for(int j=b.joint;j>0;j--){
                    double pivot=j==1?11.5:j==2?18.2:23.7;
                    a=a.yaw(amp*.225*Math.sin(wave-j*.7)+(pose==Pose.CLOUD_TURN?.16:0),pivot)
                        .tilt(amp*.077*Math.cos(wave-j*.75),pivot,.5);
                }
                p[i]=a.roll(bank,0).move(0,lift,0);
            }
            for(int k=0;k<6;k++){
                int[] r=SIDES[k];
                int w=(int)Math.ceil(k==2||k==3?b.w:b.l),h=(int)Math.ceil(k>=4?b.w:b.h);
                if(u+w>=ATLAS){v+=row+2;u=1;row=0;}
                if(v+h>=ATLAS)throw new IllegalStateException("atlas overflow");
                faces.add(new Face(b.name,k,u,v,w,h,p[r[0]],p[r[1]],p[r[2]],p[r[3]]));
                u+=w+2;row=Math.max(row,h);
            }
        }
        return faces;
    }
}
