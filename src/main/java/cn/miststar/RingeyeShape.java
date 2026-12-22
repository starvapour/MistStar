package cn.miststar;

import java.util.*;

/**
 * Anonymous Tianyuan silhouette. Y up, Z forward, 16 units per block.
 * Modes 0, 1 and 2 correspond to watch, brace and guard. Phase is in cycles.
 * No emissive elements. No registration or world code.
 */
final class RingeyeShape {
    private RingeyeShape() {}
    public record V(double x,double y,double z) {}
    public record Face(V a,V b,V c,V d,V normal,int argb,int span){}
    public record Box(String tag,int group,V centre,V half,V x,V y,V z) {}
    public record Frame(List<Face> solid,List<Box> parts) {}
    static Frame frame(double phase,boolean walking,int mode) {
        if(!Double.isFinite(phase)) throw new IllegalArgumentException("phase");
        Build b=new Build(2*Math.PI*(phase-Math.floor(phase)),walking,mode);
        b.mass();
        return new Frame(List.copyOf(b.fs),List.copyOf(b.bs));
    }
    private static final class Build {
        final List<Box> bs=new ArrayList<>();
        final List<Face> fs=new ArrayList<>();
        final double t;
        int g;
        final boolean walking;
        final int mode;
        Build(double t,boolean walking,int mode){this.t=t;this.walking=walking;this.mode=mode;}
        V spine(double y){
            double v=Math.max(0,(y-9)/23);
            return new V((1.62+.52*Math.sin(t))*Math.sin(2*Math.PI*v)*Math.min(1,v*3),
                         y,.67-1.9*Math.sin(5.4*v+.36)+.69*v*Math.cos(t+.8*v));
        }
        void mass(){
            // The base, waist and upper tip share a supple continuous axis.
            int[] dye={0x81525c,0xa76458,0xd88a66,0xe4a778,0xf9c986,0xf5d7a6,0xefcca1,0xf4d2aa,
                     0xe7b691,0xd69479,0xba6d62,0x94515a,0xb66b61,0xf3bd84,0xf1ce99,0xf9deb0,0xffeaca};
            double[] widths={4.2,5.75,6.08,5.52,4.89,4.15,3.88,3.63,3.44,3.77,4.22,4.81,5.28,4.62,3.76,2.8,1.83};
            for(int j=0;j<17;j++){
                double y=8.35+1.375*j;
                // 原冠顶 31.28 像素。收短顶端两节，保留额顶独立折面及足底，二格通行。
                V p=spine(y-(j==16?.48:j==15?.18:0));double w=widths[j];
                origin=p;
                box("flesh",0,0,0,w,1.86,w*.695,dye[j]);
                box("flesh",0,.013,0,w*.73,1.83,w*.95,dye[j]);
                reset();
            }
            for(int i=0;i<4;i++) leg(i);
            ring();
            filter();
            for (int side:new int[]{-1,1}) tether(side);
        }
        void leg(int i){
            double angle=Math.PI*(.25+.5*i)+.15;
            double sx=Math.sin(angle),cz=Math.cos(angle);
            double[] r={2.29,3.61,5.63,7.48,8.05,7.93,7.92,8.42,9.44};
            double[] h={9.48,10.44,10.1,8.84,6.85,4.91,3.22,1.85,1.03};
            double[] w={2.57,3.05,2.78,2.55,2.29,1.93,1.65,1.52};
            int[] shade={0xb56c56,0xf2b672,0xf5cd8f,0xc47558,0xa2554c,0x874555,0x61384c,0x4e3949};
            V a=null;
            for(int j=0;j<r.length;j++){
                double side=Math.sin(Math.PI*j/8)*(.93+.22*Math.sin(t+i));
                double swing=walking?(i%2==0?1:-1):0;
                double weight=j/8.;
                V b=new V(r[j]*sx+side*cz,h[j]+.72*Math.max(0,swing*Math.sin(t))*weight*weight,
                        r[j]*cz-side*sx+.85*weight*weight*swing*Math.cos(t));
                if(j>0)line(i+1,a,b,w[j-1],shade[j-1],.36);
                a=b;
            }
            radial(a,angle);g=i+1;
            box("sole",0,-.445,.21,1.92,1.17,2.58,0x493345);
            box("heel",0,.045,.12,1.67,.68,2.06,0x915255);
            reset();
        }
        void radial(V centre,double angle){
            double s=Math.sin(angle),c=Math.cos(angle);
            origin=centre;axisX=new V(c,0,-s);axisZ=new V(s,0,c);
        }
        // 第329章。柔软滤器随躯体起伏，呼吸孔处的三道褶纹区别于眼环。
        void filter() {
            origin=spine(16.72);
            box("seal",0,0,1.75,3.46,2.08,1.13,0x694055);
            box("fold",0,.02,2.30,2.81,1.72,.79,0x659795);
            for (int i=-1;i<=1;i++)
                box("pleat",.01*i,.04+.48*i,2.71,2.42-.27*Math.abs(i),.27,.35,i==1?0xcce7c4:0x9cc6b0);
            for (int side:new int[]{-1,1}) {
                box("fastener",side*1.56,.16,2.37,.48,.85,.39,0xf7c282);
                box("tab",side*1.56,.12,2.62,.31,.37,.15,0x834259);
            }
            reset();
        }
        // 静电辅助肢分别着地，视野记录期只改变触点与承重姿态，不会悬浮。
        void tether(int side) {
            V shoulder=spine(14.);
            V a=new V(shoulder.x+side*1.61,14.,shoulder.z+.28);
            boolean grip=mode==1;
            double wave=.34*Math.sin(t+.4*side);
            double bend=mode==2?1.70:0;
            V[] points={new V(shoulder.x+side*3.4,13.32,shoulder.z+.78),
                new V(side*(grip?6.65:5.04),12.27+bend,.21+wave),
                new V(side*(grip?8.17:6.24),grip?9.29:10.38+bend,.18+wave),
                new V(side*(grip?8.72:6.61),grip?5.62:8.40+bend,-.29+wave),
                new V(side*(grip?9.12:6.26),grip?2.65:7.03+bend+.53*wave,.00),
                new V(side*(grip?9.45:5.8),grip?.57:6.12+bend+wave,.21)};
            int[] tones={0xb66958,0xecad70,0xe5a56d,0xc17e6a,0x8e555b,0x664356};
            for(int i=0;i<points.length;i++){
                V b=points[i];
                line(5,a,b,1.18-.104*i,tones[i],.21);
                a=b;
            }
            origin=a;
            box("pad",0,-.18,0,1.56,.43,1.68,0x754955);
            box("rim",0,-.465,0,1.88,.21,1.90,0x4d3549);
            reset();
        }
        void ring(){
            // Sixteen bays encircle the same part of the body. Every fourth
            // bay carries a larger simple eye instead of four compound eyes.
            V pivot=spine(24.15);
            for(int j=0;j<16;j++){
                radial(pivot,j*Math.PI/8);
                box("brow",0,.001*j,2.59,1.104,j%4==0?2.94:2.27,1.064,0x874453);
                box("orbit",0,.001*j,3.07,1.216,j%4==0?2.19:1.86,.354,0x422b46);
                if(mode==2 && j%4!=0) {
                    box("lid",0,0,3.32,1.13,1.7,.36,0xa7655d);
                    box("crease",0,-.17,3.49,1.11,.30,.18,0x623747);
                } else if(j%4==0){
                    box("plain",0,0,3.265,1.175,1.907,.345,0x7edab5);
                    box("iris",0,mode==1?.17:0,3.41,.877,1.314,.277,0x26576a);
                    box("glint",-.207,mode==1?.54:.419,3.536,.331,.36,.086,0xf5ffe1);
                    box("reflex",.197,-.427,3.534,.18,.18,.093,0x4cbba4);
                } else {
                    for(int s:new int[]{-1,1})for(int q:new int[]{-1,1}){
                        box("compound",s*.316,q*.445+.046*Math.sin(j+s*.8),3.27,.529,.723,.312,q>0?0x87e5c2:0x55baa4);
                    }
                }
                reset();
            }
        }
        void line(int id,V a,V b,double w,int hue,double extra){
            V delta=new V(b.x-a.x,b.y-a.y,b.z-a.z);
            double len=Math.sqrt(delta.x*delta.x+delta.y*delta.y+delta.z*delta.z);
            axisY=new V(delta.x/len,delta.y/len,delta.z/len);
            double m=Math.hypot(axisY.x,axisY.y);
            axisX=new V(axisY.y/m,-axisY.x/m,0);
            axisZ=new V(axisX.y*axisY.z,-axisX.x*axisY.z,m);
            origin=a;g=id;
            box("support",0,len*.5,0,w,len+extra,w*.93,hue);
            reset();
        }
        V axisX=new V(1,0,0),axisY=new V(0,1,0),axisZ=new V(0,0,1),origin=new V(0,0,0);
        void reset(){
            axisX=new V(1,0,0);axisY=new V(0,1,0);axisZ=new V(0,0,1);origin=new V(0,0,0);g=0;
        }
        V orient(V p){
            return new V(axisX.x*p.x+axisY.x*p.y+axisZ.x*p.z,axisX.y*p.x+axisY.y*p.y+axisZ.y*p.z,axisX.z*p.x+axisY.z*p.y+axisZ.z*p.z);
        }
        V world(double x,double y,double z){
            V d=orient(new V(x,y,z));return new V(origin.x+d.x,origin.y+d.y,origin.z+d.z);
        }
        void box(String tag,double x,double y,double z,double w,double h,double d,int color){
            double a=w/2,b=h/2,c=d/2;
            V u=orient(new V(1,0,0)),v=orient(new V(0,1,0)),n=orient(new V(0,0,1));
            bs.add(new Box(tag,g,world(x,y,z),new V(a,b,c),u,v,n));
            V[] p=new V[8];
            for(int i=0;i<8;i++)p[i]=world(x+((i&1)==1?a:-a),y+((i&2)==2?b:-b),z+((i&4)==4?c:-c));
            int argb=color|0xff000000; int tex=switch(tag){case "flesh","support"->5;case "compound"->8;default->1;};
            quad(p,4,5,7,6,n,argb,tex); quad(p,1,0,2,3,neg(n),argb,tex);
            quad(p,5,1,3,7,u,argb,tex); quad(p,0,4,6,2,neg(u),argb,tex);
            quad(p,6,7,3,2,v,argb,tex); quad(p,0,1,5,4,neg(v),argb,tex);
        }
        V neg(V v){return new V(-v.x,-v.y,-v.z);}
        void quad(V[] p,int a,int b,int c,int d,V norm,int color,int span){
            fs.add(new Face(p[a],p[b],p[c],p[d],norm,color,span));
        }
    }
}
