package cn.miststar;

import java.util.*;

/** Chapter 1007. Coordinates refer to the recorded field, never a physical body in the world. */
final class DriftOptics {
    record P(double x,double y,double z) {
        P sub(P q) {return new P(x-q.x,y-q.y,z-q.z);}
        P cross(P q) {return new P(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        P mul(double t) {return new P(x*t,y*t,z*t);}
        P unit() {return mul(1/Math.sqrt(x*x+y*y+z*z));}
    }
    interface Sink {void face(int tile,int light,int rgba,P a,P b,P c,P d);}
    private record Face(int tile,int a,int b,int c,int d) {}
    private static final int[][] WIND={{0,4,6,2},{5,1,3,7},{0,1,5,4},{6,7,3,2},{1,0,2,3},{4,5,7,6}};
    private static final int[] DELTAS={-1,1,-32,32,-1024,1024};
    private final Face[] skin;
    private final P[] rest;
    private final int[] roots;
    private static int key(int x,int y,int z) {return (z*32+y)*32+x;}

    DriftOptics(float[][] cells) {
        // Strip only inside faces. Every exposed half-pixel corner is indexed once across all 181 boxes.
        var occupied=new TreeMap<Integer,Integer>();
        for(var r:cells)
            for(int x=(int)(r[0]*2);x<r[3]*2;x++)
                for(int y=(int)(r[1]*2);y<r[4]*2;y++)
                    for(int z=(int)(r[2]*2);z<r[5]*2;z++)
                        if(occupied.put(key(x,y,z),(int)r[6])!=null)throw new IllegalArgumentException("Overlapping image cells");
        var order=new LinkedHashMap<Integer,Integer>();
        var faces=new ArrayList<Face>();
        occupied.forEach((index,tile)->{
            int x=index%32,y=index/32%32,z=index/1024;
            int[] q=new int[8];
            for(int i=0;i<8;i++)q[i]=order.computeIfAbsent(key(x+(i&1),y+((i>>1)&1),z+(i>>2)),k->order.size());
            for(int i=0;i<6;i++)if(!occupied.containsKey(index+DELTAS[i])) {
                var f=WIND[i];
                faces.add(new Face(tile,q[f[0]],q[f[1]],q[f[2]],q[f[3]]));
            }
        });
        skin=faces.toArray(Face[]::new);
        rest=order.keySet().stream().map(i->new P((i%32-16)*.5,(i/32%32-13)*.5,(i/1024-16)*.5)).toArray(P[]::new);
        // Anchor the thin ends of the ripples to vertices of the pale outer swatch.
        int[] pale={71,72,78,84,99,101,107,110,112,125,132,169,170,176,179};
        roots=new int[pale.length];
        for(int i=0;i<pale.length;i++) {
            var r=cells[pale[i]];
            if(r[6]!=9)throw new IllegalArgumentException("Missing ripple anchor");
            roots[i]=order.get(key((int)(r[0]*2),(int)(r[4]*2),(int)(r[2]*2)));
        }
    }

    static double factor(double progress) {
        double t=Math.clamp(progress/42.,0,1);
        return 1+2*t*t*(3-2*t);
    }
    void draw(double age,double progress,boolean copied,Sink out) {
        double scale=.0455*factor(progress);
        var points=new P[rest.length];
        double dx=.38*Math.sin(age*.039),dz=.42*Math.cos(age*.039),dy=.33*Math.sin(age*.071);
        double spin=.47*Math.sin(age*.02),c=Math.cos(spin),s=Math.sin(spin);
        for(int i=0;i<rest.length;i++) {
            var v=rest[i];
            double radial=Math.hypot(v.x,v.z);
            double tip=Math.clamp((radial-2.6)*.53,0,1);
            double crest=Math.clamp((v.y-1.85)*.88,0,1);
            double phi=Math.atan2(v.z,v.x)*2+age*.115-radial*.64;
            double bow=tip*Math.sin(phi)*.081;
            double x=v.x*(1+bow)+.37*crest*Math.sin(age*.1+v.z*.5);
            double z=v.z*(1+bow)+.32*crest*Math.cos(age*.1+v.x*.5);
            double y=v.y+tip*.73*Math.cos(phi)+crest*.25*Math.sin(age*.075+v.x*.42);
            points[i]=new P((x*c-z*s+dx)*scale,.9375+(y+dy)*scale,(x*s+z*c+dz)*scale);
        }
        for(var f:skin)out.face(f.tile,7,-1,points[f.a],points[f.b],points[f.c],points[f.d]);
        for(int i=0;i<roots.length;i++) {
            var base=points[roots[i]];
            var v=rest[roots[i]];
            double phi=Math.atan2(v.z,v.x)+spin;
            double phase=phi*2+age*.115;
            double length=(i>=11?1.3:1.76)+.3*Math.cos(phase+i);
            double radial=Math.clamp(4.13-Math.hypot(v.x,v.z),-.24,.56);
            for(int k=0;k<3;k++) {
                double bend=Math.sin(phase-k*.52);
                double x=Math.cos(phi)*radial*.33-Math.sin(phi)*bend*.33;
                double z=Math.sin(phi)*radial*.33+Math.cos(phi)*bend*.33;
                var tip=new P(base.x+scale*x,base.y+scale*length*.33*(1-.28*Math.cos(phase)),base.z+scale*z);
                whisker(out,base,tip,scale*(.159-k*.03),k);
                base=tip;
            }
        }
        // Two broken bands at right angles make the acquisition marks legible from either side.
        boolean locked=progress>=42 && !copied;
        int trim=copied?0x9aa9b7ff:locked?0xffc570ff:0x8cd3dfff;
        double cursor=Math.PI*Math.clamp(progress/42.,0,1)-Math.PI/2;
        for(int axis=0;axis<2;axis++) {
            for(int j=0;j<48;j++) {
                double theta=j*Math.PI/24;
                if(j%12>3 && j%12<9 || j%24<4 || j%24>20)continue;
                if(axis==1 && (j==12 || j==36))continue;
                boolean major=j%12==0;
                mark(out,axis,theta,.855,major?.056:.036,major?.038:.011,major?.027:.013,major?trim:0x48748dff,major?12:7);
            }
            for(int j=-1;j<=1;j++)mark(out,axis,j*.085-Math.PI/2,.76,.015,j==0?.055:.032,.012,trim,10);
            if(progress>=0 && !copied) {
                if(axis==0 || progress<42)mark(out,axis,cursor,.811,.046,.041,.041,0xfff2c0ff,15);
                if(locked)for(int j:new int[]{-1,1})
                    mark(out,axis,Math.PI/2+j*.107,.775,.04,.034,.02,0xffd387ff,15);
            }
        }
    }
    private static void whisker(Sink out,P a,P b,double w,int step) {
        var q=new P[8];
        for(int i=0;i<8;i++) {
            var c=(i&2)==0?a:b;
            double r=(i&2)==0?w:w*.83;
            q[i]=new P(c.x+((i&1)==0?-r:r),c.y,c.z+((i&4)==0?-r:r));
        }
        for(int j=0;j<6;j++) {
            if(j==2 && step>0 || j==3 && step<2)continue;
            var f=WIND[j];
            out.face(step==0?8:9,7,-1,q[f[0]],q[f[1]],q[f[2]],q[f[3]]);
        }
    }
    private static void mark(Sink out,int axis,double a,double r,double width,double depth,double height,int tint,int light) {
        var q=new P[8];
        for(int i=0;i<8;i++) {
            double t=(i&1)==0?-width:width;
            double v=r+((i&2)==0?-depth:depth);
            double z=(i&4)==0?-height:height;
            double x=Math.cos(a)*v+Math.sin(a)*t;
            double y=Math.sin(a)*v-Math.cos(a)*t;
            q[i]=axis==0?new P(x,.9375+y,z):new P(z,.9375+y,-x);
        }
        for(int[] f:WIND)out.face(-1,light,tint,q[f[0]],q[f[1]],q[f[2]],q[f[3]]);
    }
}
