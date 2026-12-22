package cn.miststar.client.model;

import java.util.List;
import java.util.ArrayList;
import static java.lang.Math.*;

/** Client display mesh, local Y up, +Z anterior, no world or entity dependencies.
 * One turn = one display cycle. Units are model pixels, not metres.
 * Consume quads CCW (outward); use the caller's normal matrix and packed scene light.
 */
public final class CelestialDemonGeometry {
    public static final String TEXTURE="miststar:textures/entity/celestial_demon.png";
    public static final int ATLAS=512;
    private CelestialDemonGeometry(){}
    public record V(double x,double y,double z){
        public V add(V p){return new V(x+p.x,y+p.y,z+p.z);}
        public V sub(V p){return new V(x-p.x,y-p.y,z-p.z);}
        public V mul(double k){return new V(k*x,k*y,k*z);}
        public V cross(V p){return new V(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double dot(V p){return x*p.x+y*p.y+z*p.z;}
        public double length(){return sqrt(dot(this));}
        public V unit(){return mul(1/length());}
    }
    @FunctionalInterface public interface Consumer {
        /** Map a,b,c,d to upper-left, upper-right, lower-right, lower-left respectively. */
        void face(V a,V b,V c,V d,V normal,float u0,float v0,float u1,float v1);
    }
    public record Rail(V a,V b,double width,int palette){
        public void emit(int id, Consumer out){
            V e=b.sub(a).unit(), x=e.cross(abs(e.y)>.95?new V(0,0,1):new V(0,1,0)).unit();
            V y=e.cross(x), o=a.add(b).mul(.5);
            V[] h={x.mul(width/2), y.mul(width/2),e.mul(a.sub(b).length()/2+width*.16)};
            for(int f=0;f<6;f++){
                int i=f/2, sign=f%2==0?1:-1;
                V p=o.add(h[i].mul(sign)), u=h[(i+1)%3].mul(sign), v=h[(i+2)%3];
                int tx=(id%16)*32+1+(f%3)*10, ty=(id/16)*16+1+(f/3)*8;
                out.face(p.sub(u).sub(v),p.add(u).sub(v),p.add(u).add(v),p.sub(u).add(v),
                    h[i].unit().mul(sign),(tx+.02f)/ATLAS,(ty+.02f)/ATLAS,(tx+7.98f)/ATLAS,(ty+5.98f)/ATLAS);
            }
        }
    }
    private static final double[] R={.84,1.60,2.08,2.43,2.59,2.66,2.58,2.43,2.13,1.75,1.08};
    private static V rib(int j,int k,int layer){
        double angle=floorMod(k,16)*PI/8;
        double r=R[j]+.132*layer*((j&1)==0?1:-1);
        return new V(r*cos(angle),r*.79*sin(angle),2.1*(j-5));
    }
    // 定长足节共用相邻关节
    private static V step(V a,double l,double pitch,double sweep,int side){
        return a.add(new V(side*cos(sweep)*cos(pitch),sin(pitch),sin(sweep)*cos(pitch)).mul(l));
    }
    private static void band(List<Rail> m,V a,V b,double w){
        V d=b.sub(a), s=a.add(d.mul(.12)),t=a.add(d.mul(.78)),v=a.add(d.mul(.89));
        m.add(new Rail(a,s,w*1.22,3));m.add(new Rail(s,t,w,0));
        m.add(new Rail(t,v,w*.96,1));m.add(new Rail(v,b,w*.81,2));
    }
    public static List<Rail> mesh(double turns){
        if(!Double.isFinite(turns))throw new IllegalArgumentException("finite phase required");
        List<Rail> m=new ArrayList<>(352);
        for(int j=0;j<=10;j++)for(int i=0;i<8;i++){
            int k=2*i+(j&1);
            V p=rib(j,k,1), q=rib(j,k,-1);
            if(j<10){
                m.add(new Rail(p,rib(j+1,k+1,1),.215,0));
                m.add(new Rail(q,rib(j+1,k-1,-1),.209,1));
            }
            m.add(new Rail(p,q,.243,2));
            if(j==0||j==10)m.add(new Rail(q,rib(j,k+2,-1),.36,3));
        }
        // 中央脊柱与两极封口
        V a=new V(0,0,-10.5), b=new V(0,0,10.5);
        m.add(new Rail(a,b,.83,2));
        for(int k=0;k<16;k+=2){
            m.add(new Rail(a,rib(0,k,-1),.265,1));m.add(new Rail(b,rib(10,k,-1),.265,0));
        }
        double phase=(turns-floor(turns))*2*PI;
        for(int side:new int[]{-1,1})for(int row=0;row<4;row++){
            V root=rib(2+row*2,side==1?0:8,1);
            double wave=sin(phase+row*.53+.18*side);
            double sweep=(row-1.5)*.51, outer=abs(row-1.5);
            V hip=step(root,2.10,.22+.10*wave,sweep,side);
            V knee=step(hip,7.6+outer,.67+.20*wave,sweep,side);
            V heel=step(knee,9.5+outer,-.99+.18*wave,sweep+.05*wave,side);
            V tip=step(heel,3.7,-1.94+.38*wave,sweep,side);
            m.add(new Rail(root,hip,.81,2));
            band(m,hip,knee,.625);band(m,knee,heel,.486);
            m.add(new Rail(heel,tip,.315,1));
        }
        return List.copyOf(m);
    }
    public static void emit(double turns,Consumer out){
        var m=mesh(turns);for(int i=0;i<m.size();i++)m.get(i).emit(i,out);
    }
}
