package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Observation mesh. MC model pixels; -Y dorsal, -Z rostral. Phase measured in turns. */
public final class CloudWeaverGeometry {
    public static final int ATLAS = 256;
    private CloudWeaverGeometry() {}
    public record P(double x,double y,double z) {
        P sub(P p){return new P(x-p.x,y-p.y,z-p.z);}
        P cross(P p){return new P(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        P unit(){double s=sqrt(x*x+y*y+z*z);return new P(x/s,y/s,z/s);}
    }
    public record Quad(String part, int side, int u, int v, int w, int h, P a, P b, P c, P d) {
        public P normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    private record Panel(String id,int x,int y,int z,int w,int h,int l){}
    private static final List<Panel> FORM = form();
    private static List<Panel> form(){
        var p=new ArrayList<Panel>();
        p.add(new Panel("mantle",-4,-3,-5,8,6,11));
        p.add(new Panel("brow",-5,-2,-11,10,5,6));
        p.add(new Panel("snout",-3,-1,-13,6,3,2));
        p.add(new Panel("ridge",-2,-4,-8,4,1,11));
        p.add(new Panel("collar",-3,-3,-9,6,1,4));
        p.add(new Panel("keel",-2,3,-7,4,1,10));
        p.add(new Panel("waist",-3,-2,6,6,4,4));
        p.add(new Panel("stem",-2,-1,10,4,2,4));
        for(int s:new int[]{-1,1}){
            String f=s<0?"left_":"right_";
            class Wing {
                void band(String id,int x,int y,int z,int w,int h,int l){
                    p.add(new Panel(f+id,s<0?-x-w:x,y,z,w,h,l));
                }
            }
            var v=new Wing();
            v.band("eye",5,-1,-10,1,2,3);
            v.band("shoulder",4,-2,-5,4,4,11);
            v.band("fore",8,-1,-4,5,2,3);
            v.band("aft",8,-1,3,5,2,4);
            v.band("sail",13,-1,-2,4,2,10);
            v.band("arc",17,-1,2,3,2,7);
            v.band("tip",20,-1,5,2,1,6);
            v.band("lobe",0,-1,14,4,2,3);
            v.band("fluke",2,-1,17,4,1,3);
        }
        return List.copyOf(p);
    }
    // Shared seam coordinates: the shoulder and wing stay joined despite the sweep.
    private static P bend(int x,int y,int z,double a,Panel part){
        double wing=part.z< -5 || part.z>=14?0:max(0,abs(x)-4);
        double tail=part.z>=6?max(0,z-6):0;
        return new P(x + tail*.19*sin(a-.8),
                y+wing*(.245*sin(a)-.06)+tail*.17*sin(a+.8),
                z+max(0,wing-4)*.09*cos(a));
    }
    private static final int[][] SIDES={{0,2,3,1},{5,7,6,4},{0,4,6,2},
                                         {5,1,3,7},{0,1,5,4},{6,7,3,2}};
    public static List<Quad> pose(double turns){
        if(!Double.isFinite(turns))throw new IllegalArgumentException("phase");
        double phase=(turns-floor(turns))*2*PI;
        List<Quad> out=new ArrayList<>(6*FORM.size());
        int u=1,v=1,line=0;
        for(Panel p:FORM){
            P[] q=new P[8];
            for(int i=0;i<8;i++)q[i]=bend(p.x+(i&1)*p.w,p.y+((i>>1)&1)*p.h,p.z+(i>>2)*p.l,phase,p);
            for(int k=0;k<6;k++){
                int w=k<2?p.h:k<4?p.l:p.w, h=k<2?p.w:k<4?p.h:p.l;
                if(u+w>=ATLAS){u=1;v+=line+2;line=0;}
                if(v+h>=ATLAS)throw new IllegalStateException("atlas overflow");
                int[] ix=SIDES[k];
                out.add(new Quad(p.id,k,u,v,w,h,q[ix[0]],q[ix[1]],q[ix[2]],q[ix[3]]));
                u+=w+2;line=max(line,h);
            }
        }
        return List.copyOf(out);
    }
}
