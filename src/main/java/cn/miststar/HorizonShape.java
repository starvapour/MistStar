package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Derived from horizon_579_civilian_specimen 0.1.0, local +Z faces the observer */
final class HorizonShape {
    private HorizonShape() {}
    public record V(double x,double y,double z) {
        V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        V unit(){double d=Math.sqrt(x*x+y*y+z*z); return new V(x/d,y/d,z/d);}
    }
    public record Face(V a,V b,V c,V d,int argb,int span) {
        public boolean luminous(){return argb==0xffe9c4ff;}
        public V normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    private int pose,side,fin=-1;
    private boolean ear,mask,sac,tail;
    private double breath;
    private static final double PIX=.8;
    static List<Face> frame(int phase,int beat,boolean rift) {
        var m=new HorizonShape();
        m.pose=phase;
        m.breath=Math.sin(beat*Math.PI/4);
        m.body();
        if(rift) m.edge();
        return List.copyOf(m.parts);
    }
    private V vertex(double x,double y,double z) {
        if (ear) {
            double angle=side*(pose==1?.94:pose==2?.53:pose==3?.22:.04*breath);
            double dx=x-side*2.67,dz=z-3.55;
            x=side*2.67+dx*Math.cos(angle)+dz*Math.sin(angle);
            z=3.55+dz*Math.cos(angle)-dx*Math.sin(angle);
        }
        if (fin>=0) {
            double angle=switch(pose) {
                case 1 -> .39;
                case 2,3,4 -> fin<pose-2?.08:fin==pose-2?-.15:.36;
                case 5 -> .12*breath;
                default -> .06*breath;
            };
            double dy=y-5.42,dz=z-(1.06-2.32*fin);
            y=5.42+dy*Math.cos(angle)+dz*Math.sin(angle);
            z=1.06-2.32*fin+dz*Math.cos(angle)-dy*Math.sin(angle);
        }
        return new V(x*PIX,y*PIX+.14,(z+1.08)*PIX);
    }
    // Discontinuous rim on the near side of the optical link
    private void edge() {
        for(int i=0;i<28;i++) {
            double a=i*Math.PI/14;
            if(i%7==0) continue;
            box(7.84*Math.sin(a),-.15,7.95*Math.cos(a)-1.08,
                    .62+.53*Math.abs(Math.cos(a)),.14,.62+.53*Math.abs(Math.sin(a)),i%3==0?0x9c86d3:0x586196);
        }
    }
    private final List<Face> parts=new ArrayList<>();
    private void box(double x,double y,double z,double w,double h,double l,int color) {
        if (tail) {
            double t=Math.clamp((-z-5.2)/3.55,0,1);
            x+=t*.16*breath;
            z+=t*.59;
        }
        if (mask && pose==1) z-=.18;
        if (sac) {
            y-=.06*breath;
            h+=.08*breath;
        }
        V[] p=new V[8];
        for(int i=0;i<8;i++) p[i]=vertex(x+((i&1)==1?w:-w)/2,y+((i&2)==2?h:0),z+((i&4)==4?l:-l)/2);
        int span=w+h+l>4.3 ? 5:1;
        for(int[] f:new int[][]{{4,5,7,6},{1,0,2,3},{5,1,3,7},{0,4,6,2},{6,7,3,2},{0,1,5,4}})
            parts.add(new Face(p[f[0]],p[f[1]],p[f[2]],p[f[3]],0xff000000|color,span));
    }
    private void body(){
        int night=0x313249,shadow=0x3e4867,slate=0x556b89,blue=0x6e91ac,sky=0x9cbfd1;
        int silk=0xf7d594,ochre=0xd79245,rust=0x9c5435,cream=0xffe4b5;
        // Four staggered feet are an artistic inference
        box(0,2.01,-1.06,4.38,3.19,6.98,slate);
        box(0,1.71,-.56,3.65,1.03,5.92,sky);
        box(0,4.86,-1.12,3.29,.77,6.24,blue);
        for(int s:new int[]{-1,1}){
            double x=1.54*s,z=1.34+s*.27;
            box(x,1.1,z,1.49,2.77,1.91,blue);
            box(x,.50,z+.18,1.18,1.16,1.37,shadow);
            box(x,0,z+.51,1.39,.78,1.78,night);
            double r=-3.15-s*.3;
            box(1.7*s,1.15,r,1.68,2.99,2.3,slate);
            box(1.73*s,.61,r-.4,1.21,1.08,1.39,shadow);
            box(1.71*s,0,r,1.62,.79,2.28,night);
            for(int k=0;k<3;k++){
                box(x+(k-1)*.4,.12,z+1.37,.34,.38,.18,0x8e75a3);
                box(1.71*s+(k-1)*.44,.14,r+1.12,.37,.41,.21,0x8e75a3);
            }
            for(int k=0;k<3;k++){
                box(s*(2.12+.012*k),3.4-.26*k,.17-.74*k,.27,.79,.53,k==1?sky:blue);
                box(s*(2.43+.01*k),2.8-.2*k,r+.56-.56*k,.23,.64,.43,k==1?blue:shadow);
            }
        }
        // Keep the stepped tail clear of the aperture
        tail=true;
        box(0,2.8,-4.74,1.80,1.66,1.58,shadow);
        box(.22,2.15,-5.95,2.20,2.05,1.83,slate);
        box(.94,1.56,-7.11,2.59,2.45,1.97,blue);
        box(1.99,1.47,-7.97,2.38,2.44,2.29,sky);
        box(2.96,1.79,-8.38,2.06,2.25,1.65,ochre);
        box(3.9,2.41,-8.6,1.36,1.82,1.28,silk);
        box(4.48,3.03,-8.77,.82,1.47,.77,cream);
        box(1.46,3.73,-7.43,1.47,.55,.98,sky);
        box(2.57,3.67,-8.34,1.31,.59,1.04,silk);
        tail=false;
        // Facial scales and paired sacs
        box(0,2.8,2.04,3.83,2.75,2.74,blue);
        box(0,3.36,3.74,5.47,3.66,3.66,slate);
        box(0,6.83,3.5,4.28,.64,3.01,blue);
        box(0,3.03,4.36,4.12,.94,2.83,sky);
        box(0,3.68,5.59,2.16,.89,.49,sky);
        box(0,3.81,5.82,.81,.13,.10,night);
        box(0,4.23,5.89,.58,.29,.22,shadow);
        for(int s:new int[]{-1,1}){
            sac=true;
            box(s*1.13,2.91,5.09,1.38,.89,1.52,silk);
            sac=false;
            box(s*2.51,3.89,4.36,.82,2.16,2.77,blue);
            for(int k=0;k<3;k++){
                box(s*(2.13-k*.4),3.70-.18*k,5.72+.025*k,.54,.44,.33,k==1?sky:slate);
                box(s*(2.26-.59*k),6.29+.23*k,5.51+.05*k,.71,.54,.27,k==1?sky:blue);
                box(s*(2.91-.005*k),4.11+.27*k,5.11-.78*k,.18,.83,.63,k==1?slate:sky);
            }
            side=s;
            mask=true;
            double u=s*1.42;
            box(u,4.38,5.59,2.16,1.72,.65,night);
            box(u,4.13,5.63,1.64,2.21,.66,night);
            box(u,4.56,5.95,1.86,1.36,.32,0xbf591a);
            box(u,4.30,5.94,1.38,1.85,.39,0xf59c21);
            box(u,4.53,6.10,1.60,.47,.16,0xffbd38);
            box(u,4.39,6.12,.91,.32,.15,0xffdc66);
            box(u,4.91,6.13,.97,.94,.27,0x53243a);
            box(u,5.02,6.23,.67,.79,.16,0x2d2238);
            box(u-.27,5.49,6.30,.39,.35,.11,0xfff9dc);
            box(u+.34,4.85,6.28,.21,.19,.10,0xffefa2);
            mask=false;
            ear=true;
            box(3.15*s,4.72,3.52,1.55,2.20,1.58,rust);
            box(4.12*s,4.42,3.11,1.75,2.47,1.48,ochre);
            box(5.12*s,4.24,2.62,1.47,2.16,1.12,rust);
            for(int i=0;i<4;i++){
                double x=(4.56+.40*i)*s,y=4.03+.72*i,z=3.36-.33*i;
                box(x,y,z,1.97,.86,.92,i%2==0?ochre:silk);
                box(x+s*1.02,y-.18+.14*i,z-.39,.84,.64,.63,i==3?cream:i==1?silk:ochre);
                box((3.32+.29*i)*s,y+.49,4.21-.15*i,1.05,.38,.40,i%2==0?rust:silk);
            }
            ear=false;
            for(int k=0;k<3;k++) {
                fin=k;
                fin(s,k);
            }
            fin=-1;
        }
        box(0,5.98,5.56,.67,.59,.56,blue);
        box(0,6.40,5.48,1.05,.59,.69,sky);
        box(0,6.85,5.21,.57,.57,.82,slate);
        box(0,7.30,4.43,.75,.35,1.04,sky);
    }
    // Six anchored forks with twelve pale end facets
    private void fin(int side,int k){
        int base=0x514365,stalk=0x84639e,branch=0xb48bce,light=0xe9c4ff;
        double x=side*(1.06+.12*k),z=1.06-2.32*k, y=6.71+.69*k;
        box(x,5.04,z,.74,.93,.95,base);
        box(x+.26*side,5.69,z-.10,.55,y-5.58,.69,stalk);
        box(x+.53*side,y-.20,z-.26,.91,.53,.69,branch);
        box(x+.23*side,y+.19,z-.33,.43,.94,.52,stalk);
        box(x+.08*side,y+1.06,z-.53,.51,.53,.55,light);
        box(x+1.00*side,y+.08,z-.41,.51,.63,.48,stalk);
        box(x+1.31*side,y+.56,z-.61,.56,.56,.56,light);
    }
}
