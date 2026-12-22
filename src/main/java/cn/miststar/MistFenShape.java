package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Localised host and its own airborne cells. One model pixel per sixteenth of a block. */
final class MistFenShape {
    record V(double x,double y,double z) {}
    record Quad(V a,V b,V c,V d,float u,float v,float U,float V,boolean vapor,boolean pressure) {}
    private static final int[][] F={{0,2,3,1},{5,7,6,4},{2,6,4,0},{7,3,1,5},{4,5,1,0},{2,3,7,6}};
    private static final int PITCH=0,SLATE=1,SEAM=2,PLATE=3,IVORY=4,UNDER=5,SMOKE=6,DENSE=7;
    private final List<Quad> quads=new ArrayList<>(460);
    private final boolean tall;
    private final double t;
    private int serial;
    private MistFenShape(int frame,boolean tall) {
        this.tall=tall;
        t=(frame&31)*PI/16;
    }
    static List<Quad> pose(int frame,boolean tall,int mode) {
        var rig=new MistFenShape(frame,tall);
        if(mode!=4)rig.body(mode);
        rig.mist(mode==4);
        if(mode==2 && tall)rig.shock(frame&31);
        return List.copyOf(rig.quads);
    }
    static V p(double x,double y,double z) {return new V(x/16,y/16,z/16);}
    private void box(double x,double y,double z,double w,double h,double d,int m) {
        piece(x,y,z,w,h,d,m,0);
    }
    private void piece(double x,double y,double z,double w,double h,double d,int m,double tilt) {
        var v=new V[8];
        for(int i=0;i<8;i++) {
            double a=h*((i>>1&1)-.5),b=d*((i>>2&1)-.5);
            v[i]=p(x+w*((i&1)-.5),y+a*cos(tilt)-b*sin(tilt),z+a*sin(tilt)+b*cos(tilt));
        }
        for(int i=0;i<6;i++) {
            int[] q=F[i];
            double l=i<2?h:i<4?d:w,r=i<2?w:i<4?h:d;
            float u=m*16+.04f,k=((serial*3+i)%8)*16+.04f;
            quads.add(new Quad(v[q[0]],v[q[1]],v[q[2]],v[q[3]],u/128,k/128,
                    (float)(u+min(15.9,max(.92,l-.08)))/128,(float)(k+min(15.9,max(.92,r-.08)))/128,false,false));
        }
        serial++;
    }
    private void link(double x,double y,double z,double Y,double Z,double w,double d,int material) {
        piece(x,(y+Y)*.5,(z+Z)*.5,w,hypot(Y-y,Z-z)+.38,d,material,atan2(Z-z,Y-y));
    }
    private void leg(int s,double hip,double swing,double lift) {
        double x=s*(tall?1.49:1.73);
        double ankle=1.9+lift;
        double knee=(ankle+hip)*.51+.23;
        double forward=swing*.51-.72-lift*.82;
        double a=tall?1.65:2.35;
        link(x,hip,.32,knee,forward,a+.40,a+.51,PITCH);
        link(x,knee,forward,ankle,swing,a,a+.18,SLATE);
        link(x+s*a*.39,knee-.44,forward,ankle+.73,swing,.53,.78,SEAM);
        box(x,knee,forward-.61,a+.1,1.6,1.53,PLATE);
        box(x,ankle,swing,a+.07,1.79,a+.22,PITCH);
        box(x,lift+.81,swing-.64,a+.61,1.62,3.83,SLATE);
        box(x,lift+.53,swing-2.48,a+.35,1.06,1.37,PITCH);
        box(x+s*.12,lift+1.52,swing-1.35,a-.17,.66,1.8,SEAM);
    }
    private void arm(int s,double shoulder,double swing,double raise) {
        double x=s*(tall?4.28:5.07),a=tall?1.3:2.23;
        double elbow=shoulder-(tall?10.76:5.86)+2.1*raise;
        double z=.26-.56*swing-2.1*raise;
        double wrist=elbow-(tall?8.17:4.58)*(1-raise)+raise*2.11;
        double end=z-.55-.58*swing-raise*4;
        box(x,shoulder,-.1,a+1.24,2.73,3.04,SLATE);
        box(x,shoulder+.82,-.45,a+.51,1.56,2.8,PLATE);
        link(x,shoulder,-.07,elbow,z,a,a+.45,PITCH);
        link(x+s*.49,shoulder-1.08,-.4,elbow+.76,z-.43,.65,.81,SEAM);
        box(x,elbow,z,a+.87,1.89,a+.92,SLATE);
        link(x,elbow,z,wrist,end,a+.21,a+.36,SLATE);
        link(x+s*.5,elbow-.12,z,wrist,end-.15,.56,.79,PLATE);
        box(x,wrist,end,a+.39,1.83,1.75,PITCH);
        for(int j=-1;j<=1;j++) {
            double dz=j*.43;
            link(x+j*.51,wrist,end,wrist-1.73+raise*(2.2+j),end-.42+dz-1.29*raise,.5,.65,j==0?SEAM:PITCH);
        }
        if (s>0 && raise>.17) {
            for(int j=-1;j<=1;j+=2) {
                link(x+j*.58,wrist,end,wrist+j*raise*1.81,end-raise*2.49,.71,.81,PLATE);
                link(x+j*.58,elbow,z,elbow+j*raise*1.41,z+raise*2.26,.56,.69,PITCH);
            }
            box(x,wrist,end-1.86*raise,2.11,1.2*raise,1.01,SEAM);
        }
    }
    private void body(int mode) {
        boolean walk=mode==1;
        boolean fight=mode==2;
        double stride=walk?sin(t)*(tall?3.38:2.64):0;
        double raise=fight?.62+.38*cos(2*t):0;
        double tilt=fight?.54*sin(t*3):0;
        double hip=(tall?22.48:13.58)+(walk?.32*abs(cos(t)):0);
        double shoulder=hip+(tall?10.12:8.73);
        for(int s:new int[]{-1,1}) {
            leg(s,hip,s*stride,walk?max(0,s*cos(t))*1.51:0);
            arm(s,shoulder,s*stride*.77,s>0?raise:raise*.5);
        }
        box(0,hip+.32,.2,tall?5.25:6.14,3.14,4.21,SLATE);
        box(0,hip+2.31,0,tall?3.18:5.21,4.64,3.61,PITCH);
        box(0,shoulder-2.6,0,tall?5.13:6.84,tall?6.21:5.34,3.92,SLATE);
        box(0,shoulder-.56,.12,tall?7.8:9.57,2.51,4.31,PITCH);
        for(int j=0;j<4;j++) {
            for(int s:new int[]{-1,1}) {
                double w=tall?2.92-j*.33:3.88-j*.25;
                piece(s*(w*.5+.16),shoulder-.22-j*1.19,-1.89,w,.98,1.04,j==0?PLATE:SEAM,.18);
                box(s*(w-.26),shoulder-.4-j*1.08,.91,1.01,1.32,2.37,SLATE);
            }
            box(0,shoulder-.18-j*1.71,2.14,1.66,1.26,.99,PLATE);
        }
        double neck=tall?3.34:1.91;
        double head=shoulder+neck+(tall?2.54:2.04);
        box(0,shoulder+.99,-.36,2.34,neck+1.42,2.84,SEAM);
        box(tilt,head,-.77,tall?4.2:5.67,tall?5.63:5.1,4.49,PITCH);
        box(tilt,head+2.31,-.37,tall?3.76:4.49,1.41,3.9,SLATE);
        if (tall) {
            // Solid unbroken face plate, no sockets or mouth.
            box(tilt,head+.12,-3.08,4.99,5.86,1.57,IVORY);
            box(tilt,head+2.74,-2.94,3.91,1.17,1.34,IVORY);
            box(tilt,head-2.91,-3.12,3.01,1.04,1.22,UNDER);
            for(int s:new int[]{-1,1})box(tilt+s*2.2,head+.38,-2.11,.91,4.05,1.37,UNDER);
        } else {
            box(tilt,head,-2.79,5.02,4.29,1.41,SLATE);
            box(tilt,head-.08,-3.44,3.36,3.35,.56,PITCH);
            box(tilt,head-2.16,-2.41,3.81,1.06,1.14,PITCH);
        }
    }
    // Brief, non-solid pressure front. Never displaces the ground or an observer.
    private void shock(int frame) {
        if(frame>8)return;
        double reach=8.6+2.3*frame,r=1.45+.73*frame;
        for(int i=0;i<12;i++) {
            double a=i*PI/6,b=a+.45;
            double x=3.9-.34*frame,y=26.4-.86*frame;
            double u=r+1.17-.061*frame;
            quads.add(new Quad(p(x+cos(a)*r,y+sin(a)*r,-reach),p(x+cos(b)*r,y+sin(b)*r,-reach),
                    p(x+cos(b)*u,y+sin(b)*u,-reach+.62),p(x+cos(a)*u,y+sin(a)*u,-reach+.62),
                    .75f,.40f,.86f,.46f,true,true));
        }
    }
    private void mist(boolean loose) {
        int n=loose?26:12;
        for(int i=0;i<n;i++) {
            double a=i*2.39996+t*(i%2==0?-1:1);
            double r=loose?2+i%6:4+i%4;
            double x=r*cos(a),z=r*sin(a);
            double y=loose?2.6+(i%7)+1.03*sin(t+i):3.81+(tall?34:22)*(i+.25)/n+1.46*sin(t+i*.41);
            double w=loose?2.56:1.78,h=loose?1.25:1.87;
            double dx=w*cos(i*1.17),dz=w*sin(i*1.17);
            float u=(loose?DENSE:SMOKE)*.125f,v=(i%8)*.125f;
            quads.add(new Quad(p(x-dx,y+h,z-dz),p(x+dx,y+h,z+dz),p(x+dx+.18,y-h,z+dz),
                    p(x-dx+.18,y-h,z-dz),u,v,u+.125f,v+.125f,true,false));
        }
    }
}
