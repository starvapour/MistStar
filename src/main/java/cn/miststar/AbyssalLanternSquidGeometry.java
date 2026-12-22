package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Pure visual mesh. +Y down, mantle rear +Z, arms toward -Z. Reference plane z=-19.5 only for posed art. */
public final class AbyssalLanternSquidGeometry {
    private AbyssalLanternSquidGeometry(){}
    public static final int ATLAS=256, ARMS=8, RINGS=10, ARM_SIDES=8, CUP_SIDES=8, CUPS=4;
    public static final double GLASS_Z=-19.5;
    public static final float SCALE=.43f;
    static final double[] US={.40,.57,.75,.94};
    static final double[] MZ={-6.55,-5.85,-4.35,-2.2,.2,3.6,7.6,11.3,14.7,17.3,19.0,20.0,20.48};
    static final double[] MX={0,3.01,4.38,4.68,5.06,6.11,6.24,5.99,5.25,4.26,3.18,1.73,0};
    static final double[] MY={0,2.39,3.38,3.64,3.81,4.55,4.61,4.33,3.93,3.42,2.55,1.38,0};
    public record Vec(double x,double y,double z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec minus(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(double f){return new Vec(x*f,y*f,z*f);}
        public Vec lerp(Vec q,double f){return mul(1-f).plus(q.mul(f));}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public double mag(){return Math.sqrt(dot(this));}
        public Vec unit(){double a=mag();if(a<1e-7)throw new IllegalStateException("degenerate vector");return mul(1/a);}
    }
    public record Point(Vec p,float u,float v){}
    public record Face(String material,int arm,int organ,Point a,Point b,Point c,Point d){}
    public record Curve(Vec p,Vec q,Vec r,Vec s){
        public Vec at(double t){double u=1-t;return p.mul(u*u*u).plus(q.mul(3*u*u*t)).plus(r.mul(3*u*t*t)).plus(s.mul(t*t*t));}
        public Vec tan(double t){double u=1-t;return q.minus(p).mul(3*u*u).plus(r.minus(q).mul(6*u*t)).plus(s.minus(r).mul(3*t*t)).unit();}
    }
    public record Cup(Vec root,Vec rim,Vec direction,Vec across,double radius,boolean touching){}
    public record Color(int red,int green,int blue){}
    static double sat(float f){return Math.max(0,Math.min(1,f));}
    static double rad(int i){return (i+.5)*2*Math.PI/ARMS;}
    static Vec ray(double a,double r,double z){return new Vec(r*Math.cos(a),r*.84*Math.sin(a),z);}
    static Vec front=new Vec(0,0,-1);
    static double s2(double f){return f*f*(3-2*f);}
    static double phase(float age){return (age%96)*2*Math.PI/96;}
    public static Color spotsColor(float morph){
        double a=s2(sat(morph));
        return new Color((int)Math.round(96-38*a),(int)Math.round(89+75*a),(int)Math.round(157+8*a));
    }
    public static boolean target(int i){return i%2==0;}
    public static Curve arm(int i,float age,float adherence){
        if(i<0||i>=ARMS)throw new IllegalArgumentException("arm");
        double a=rad(i),m=s2(sat(adherence)),p=phase(age),l=(i%3-1)*.26;
        var root=ray(a,2.45,-5.21);
        var n1=ray(a+.21+.18*Math.sin(p+a),4.00,-8.59+l);
        var n2=ray(a+.16+.30*Math.sin(p*.77+a*.9),6.32+.43*Math.cos(p+a),-12.2-l);
        var n3=ray(a+.33+.22*Math.sin(p*.7+a),5.14+.52*Math.sin(p+a),-16.7+l);
        var c1=ray(a,4.52,-9.27+l);
        var c2=ray(a+.25,7.04+(target(i)?.0:.70),target(i)?-18.86:-15.43);
        var c3=ray(a+.46,(target(i)?9.39:10.2)+l,target(i)?-19.03:-16.31);
        return new Curve(root,n1.lerp(c1,m),n2.lerp(c2,m),n3.lerp(c3,m));
    }
    static Vec reject(Vec v,Vec axis){return v.minus(axis.mul(v.dot(axis)));}
    public static double armRadius(int i,double t){
        return .29+1.04*Math.pow(1-t,.79)+.04*(i%2);
    }
    static Vec ring(Vec p,Vec axis,Vec u,double r,double ratio,int k,int n){
        double a=(k%n)*2*Math.PI/n;
        Vec w=axis.cross(u).unit();
        return p.plus(u.mul(Math.cos(a)*r)).plus(w.mul(Math.sin(a)*r*ratio));
    }
    public static Vec armPoint(int i,Curve s,double t,int k){
        Vec axis=s.tan(t);
        Vec seed=ray(rad(i)+1.57,1,0).unit();
        return ring(s.at(t),axis,reject(seed,axis).unit(),armRadius(i,t),.92,k,ARM_SIDES);
    }
    public static Cup cup(int i,int j,float age,float adherence){
        double t=US[j],m=s2(sat(adherence));boolean reach=target(i)&&j==CUPS-1;
        var s=arm(i,age,adherence);
        var axis=s.tan(t);var u=ray(rad(i)+1.57,1,0).unit();
        Vec inward=ray(rad(i),-1,0).unit();
        Vec seed=inward.mul(1-t*.47).plus(front.mul(.46+t*.50*m));
        Vec d=reject(seed,axis).unit();
        // The measured last cup seats on the display plane in four arms only.
        Vec d2=reach?d.lerp(front,m).unit():d;
        var a=s.at(t).plus(d.mul(.88*armRadius(i,t)));
        var free=a.plus(d2.mul(.48-.063*j));
        Vec c=reach?free.lerp(new Vec(free.x,free.y,GLASS_Z),m):free;
        double rn=.53-.063*j+(i%2)*.017;
        return new Cup(a,c,d2,reject(u,d2).unit(),rn,reach&&m>.999999);
    }
    static Point pt(Vec p,double u,double v){return new Point(p,(float)(u/ATLAS),(float)(v/ATLAS));}
    static Face quad(String type,int arm,int organ,Vec a,Vec b,Vec c,Vec d,double x,double X,double y,double Y){
        return new Face(type,arm,organ,pt(a,x,y),pt(b,x,Y),pt(c,X,Y),pt(d,X,y));
    }
    static void row(List<Face> g,String m,int id,int n,Vec[] a,Vec[] b,double U,double X,double V,double end){
        for(int i=0;i<a.length;i++){
            int j=(i+1)%a.length;
            double v=V+(end-V)*i/a.length,y=V+(end-V)*(i+1)/a.length;
            if(a[i].minus(a[j]).mag()<1e-7)g.add(quad(m,id,n,b[j],b[i],a[i],a[i],X,U,v,y));
            else g.add(quad(m,id,n,a[i],a[j],b[j],b[i],U,X,v,y));
        }
    }
    static void mantle(List<Face> g){
        final int N=12;var A=new Vec[N];var B=new Vec[N];
        for(int i=0;i<MZ.length-1;i++){
            for(int k=0;k<N;k++){
                double p=k*2*Math.PI/N;
                A[k]=new Vec(MX[i]*Math.cos(p),MY[i]*Math.sin(p),MZ[i]);
                B[k]=new Vec(MX[i+1]*Math.cos(p),MY[i+1]*Math.sin(p),MZ[i+1]);
            }
            row(g,"mantle",-1,-1,A,B,8+144*i/(double)(MZ.length-1),8+144*(i+1)/(double)(MZ.length-1),8,68);
        }
    }
    static void crown(List<Face> g){
        double[] z={-7.62,-7.20,-6.72,-6.14,-5.62};
        double[] xs={0,1.36,2.44,2.83,2.72};double[] ys={0,1.11,2.06,2.44,2.38};
        Vec[] A=new Vec[12],B=new Vec[12];
        for(int i=0;i<z.length-1;i++){
            for(int k=0;k<A.length;k++){
                double a=k*Math.PI*2/A.length;
                A[k]=new Vec(xs[i]*Math.cos(a),ys[i]*Math.sin(a),z[i]);
                B[k]=new Vec(xs[i+1]*Math.cos(a),ys[i+1]*Math.sin(a),z[i+1]);
            }
            row(g,"crown",-1,-1,A,B,114+32*i/4.0,114+32*(i+1)/4.0,178,215);
        }
    }
    static void eyes(List<Face> g){
        for(int s:new int[]{-1,1}){
            Vec[] A=new Vec[10],B=new Vec[10];
            int x=s<0?156:202;
            for(int i=0;i<6;i++){
                double u=Math.PI*i/6,v=Math.PI*(i+1)/6;
                for(int k=0;k<A.length;k++){
                    double q=k*2*Math.PI/A.length;
                    A[k]=new Vec(s*4.04+1.22*Math.sin(u)*Math.cos(q),-.85+1.07*Math.sin(u)*Math.sin(q),-3.88-1.56*Math.cos(u));
                    B[k]=new Vec(s*4.04+1.22*Math.sin(v)*Math.cos(q),-.85+1.07*Math.sin(v)*Math.sin(q),-3.88-1.56*Math.cos(v));
                }
                row(g,"eye",s,-1,A,B,x+36*i/6.0,x+36*(i+1)/6.0,132,164);
            }
        }
    }
    static void fins(List<Face> g,float age,float touch){
        for(int s:new int[]{-1,1}){
            int x=s<0?159:209;
            double flutter=.32*Math.sin(phase(age)*1.33)*(1-.57*sat(touch));
            Vec p0=new Vec(s*5.27,-.56,11.2),p1=new Vec(s*4.05,-.72,17.4);
            Vec p2=new Vec(s*1.73,-.38,20.21),p3=new Vec(s*5.72,.14+flutter,20.2);
            Vec p4=new Vec(s*9.71,1.25+flutter,16.22),p5=new Vec(s*8.09,.19+flutter,13.45);
            Vec local=new Vec(s*6.13,-.07+.5*flutter,16.0);
            var outer=List.of(p0,p1,p2,p3,p4,p5);
            for(int i=0;i<6;i++){
                var a=outer.get(i);var b=outer.get((i+1)%6);
                double u=x+3+31*i/6.0;
                g.add(quad("fin",s,-1,a,b,local,local,u,u+3.36,8,52));
                g.add(quad("fin",s,-1,a,local,b,b,u,u+3.36,8,52));
            }
        }
    }
    static void arms(List<Face> g,float age,float touch){
        for(int i=0;i<ARMS;i++){
            int x=8+(i%4)*58,y=82+(i/4)*20;var s=arm(i,age,touch);
            for(int j=0;j<RINGS+1;j++){
                Vec[] A=new Vec[ARM_SIDES],B=new Vec[ARM_SIDES];
                double t=j/(double)(RINGS+1),v=(j+1)/(double)(RINGS+1);
                for(int k=0;k<A.length;k++){
                    A[k]=armPoint(i,s,t,k);B[k]=(j==RINGS)?s.at(1):armPoint(i,s,v,k);
                }
                row(g,"arm",i,-1,A,B,x+54*t,x+54*v,y,y+16);
            }
        }
    }
    static Vec[] cupRing(Cup c,Vec p,double size){
        var out=new Vec[CUP_SIDES];
        for(int h=0;h<out.length;h++)out[h]=ring(p,c.direction,c.across,c.radius*size,1,h,CUP_SIDES);
        return out;
    }
    static void cups(List<Face> g,float age,float touch){
        for(int i=0;i<ARMS;i++)for(int j=0;j<CUPS;j++){
            var c=cup(i,j,age,touch);
            var a=cupRing(c,c.root,.81);var b=cupRing(c,c.rim,1.);var d=cupRing(c,c.rim.minus(c.direction.mul(.019)),.73);
            var e=cupRing(c,c.root.lerp(c.rim,.33),.57);
            var w=c.root.lerp(c.rim,.27);var k=new Vec[CUP_SIDES];
            java.util.Arrays.fill(k,w);
            row(g,"sucker",i,j,a,b,8,25,135,172);
            row(g,"sucker",i,j,b,d,25,42,135,172);
            row(g,"sucker",i,j,d,e,42,59,135,172);
            row(g,"sucker",i,j,e,k,59,77,135,172);
            for(int h:new int[]{1,5}){
                Vec l=d[h],r=d[h+1];Vec mid=l.lerp(r,.5);
                // Very short inward lip interruptions; no weapon-like points outside the cup.
                Vec inner=mid.lerp(c.rim,.31).minus(c.direction.mul(.061));
                Vec top=mid.minus(c.direction.mul(.022));
                Vec foot=c.root.lerp(mid,.92);
                g.add(quad("ringlet",i,j,l,top,inner,inner,91,111,136,159));
                g.add(quad("ringlet",i,j,top,r,inner,inner,91,111,136,159));
                g.add(quad("ringlet",i,j,r,foot,inner,inner,91,111,136,159));
                g.add(quad("ringlet",i,j,foot,l,inner,inner,91,111,136,159));
            }
        }
    }
    public static List<Face> mesh(float age,float glassPose){
        var g=new ArrayList<Face>(2450);
        mantle(g);crown(g);eyes(g);fins(g,age,glassPose);arms(g,age,glassPose);cups(g,age,glassPose);
        return List.copyOf(g);
    }
    public static boolean spotted(Face q){return q.material.equals("mantle")||q.material.equals("arm");}
}
