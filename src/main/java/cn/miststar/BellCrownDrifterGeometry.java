package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/** Independent dome, crown, mantle and ordinary sensory tips; visual sampling only. */
public final class BellCrownDrifterGeometry {
    private BellCrownDrifterGeometry() {}
    public static final int ATLAS_EDGE=128, TILE=16;
    public static final int DOME=0, DOME_LIP=1, DOME_UNDER=2, CROWN=3, CROWN_BASE=4, TENDRIL=5, PIP=6, LENS=7, PUPIL=8, FILAMENT=9, MANTLE=10, CROWN_STRIPE_UV=16;
    public static final String TEXTURE="miststar:textures/entity/bell_crown_drifter.png";
    public static final double STUDY_CYCLE=6.4;
    public static final double PREVIEW_WATER_HEIGHT=4.2;
    public record Point(double x,double y,double z){
        Point add(Point a){return new Point(x+a.x,y+a.y,z+a.z);}
        Point sub(Point a){return new Point(x-a.x,y-a.y,z-a.z);}
        Point mul(double n){return new Point(x*n,y*n,z*n);}
        Point cross(Point a){return new Point(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        double dot(Point a){return x*a.x+y*a.y+z*a.z;}
        Point unit(){double q=Math.sqrt(dot(this));if(q<1e-10)throw new IllegalStateException("singular geometry");return mul(1/q);}
    }
    public record Vertex(Point p,double u,double v) {}
    public record Triangle(String part,int material,Vertex a,Vertex b,Vertex c) {}
    public record Arm(String id,List<Point> stations,Point trueEyeCenter) {}
    public record Eye(String id,Point base,Point center,String site) {}
    public record Mesh(List<Triangle> triangles,List<Arm> arms,List<Eye> eyes) {}
    @FunctionalInterface public interface SurfaceSink {
        void triangle(String part,int material,Vertex a,Vertex b,Vertex c);
    }
    private static Point p(double x,double y,double z){return new Point(x,y,z);}
    private static final Point X=p(1,0,0),Y=p(0,1,0),Z=p(0,0,1);
    private static final class B {
        final ArrayList<Triangle> t=new ArrayList<>();
        final ArrayList<Arm> arms=new ArrayList<>();
        final ArrayList<Eye> eyes=new ArrayList<>();
        Vertex uv(Point q,int m,double u,double v){
            return new Vertex(q,(m%8*TILE+.5+15*u)/ATLAS_EDGE,(m/8*TILE+.5+15*v)/ATLAS_EDGE);
        }
        void tri(String n,int m,Vertex a,Vertex b,Vertex c,Point direction){
            Point cross=b.p.sub(a.p).cross(c.p.sub(a.p));
            if(cross.dot(direction)<0){var k=b;b=c;c=k;}
            if(cross.dot(cross)<1e-12)throw new IllegalStateException("degenerate triangle "+n);
            t.add(new Triangle(n,m,a,b,c));
        }
        void q(String n,int m,Point a,Point b,Point c,Point d,Point direction){
            var u=uv(a,m,0,0);var v=uv(b,m,1,0);var w=uv(c,m,1,1);var x=uv(d,m,0,1);
            tri(n,m,u,v,w,direction);tri(n,m,u,w,x,direction);
        }
        void box(String n,int m,double x,double y,double z,double w,double h,double d) {
            Point[] k={p(x,y,z),p(x+w,y,z),p(x+w,y+h,z),p(x,y+h,z),p(x,y,z+d),p(x+w,y,z+d),p(x+w,y+h,z+d),p(x,y+h,z+d)};
            int[][] faces={{0,1,2,3},{5,4,7,6},{4,0,3,7},{1,5,6,2},{3,2,6,7},{4,5,1,0}};
            Point[] norm={Z.mul(-1),Z,X.mul(-1),X,Y,Y.mul(-1)};
            for(int i=0;i<6;i++){int[] f=faces[i];q(n,m,k[f[0]],k[f[1]],k[f[2]],k[f[3]],norm[i]);}
        }
        // Shared station rings are generated once and used on both sides of every junction.
        void tube(String n,Point[] s,double[] rw,double[] rh,Point ref,int sides,IntBinaryOperator mat){
            var v=new Point[s.length][sides];var tangent=new Point[s.length];
            for(int i=0;i<s.length;i++){
                tangent[i]=s[Math.min(i+1,s.length-1)].sub(s[Math.max(i-1,0)]).unit();
                Point a=ref.cross(tangent[i]).unit(),b=tangent[i].cross(a).unit();
                for(int j=0;j<sides;j++){
                    double a0=Math.PI*2*(j+.5)/sides;
                    v[i][j]=s[i].add(a.mul(Math.cos(a0)*rw[i])).add(b.mul(Math.sin(a0)*rh[i]));
                }
            }
            for(int i=0;i<s.length-1;i++)for(int j=0;j<sides;j++){
                int k=(j+1)%sides;
                var a=v[i][j];var b=v[i][k];var c=v[i+1][k];var d=v[i+1][j];
                Point outward=a.add(b).mul(.5).sub(s[i]).add(c.add(d).mul(.5).sub(s[i+1]));
                q(n,mat.applyAsInt(i,j),a,b,c,d,outward);
            }
            for(int i:new int[]{0,s.length-1})for(int j=0;j<sides;j++){
                int k=(j+1)%sides;
                int m=mat.applyAsInt(Math.min(i,s.length-2),j);
                double ja=2*Math.PI*(j+.5)/sides,ka=2*Math.PI*(k+.5)/sides;
                tri(n,m,uv(s[i],m,.5,.5),uv(v[i][j],m,.5+.5*Math.cos(ja),.5+.5*Math.sin(ja)),uv(v[i][k],m,.5+.5*Math.cos(ka),.5+.5*Math.sin(ka)),tangent[i].mul(i==0?-1:1));
            }
        }

        Point ring(double r,double y,double ang,double phase) {
            double scallop=1+.034*Math.cos(5*ang+.18)+.018*Math.sin(3*ang+.24);
            double rocking=.052*Math.sin(3*ang-phase)*(r/8.5);
            return p(r*scallop*Math.cos(ang),y+rocking,.947*r*scallop*Math.sin(ang));
        }
        // Profile is an actual closed surface of revolution with a rim, an outer face and a curved underside.
        void dome(double phase) {
            double[][] shape={{.55,14.43},{2.36,14.56},{4.26,14.05},{5.83,13.24},{7.01,12.02},
                {7.98,10.59},{8.34,9.28},{8.15,8.87},{7.65,9.05},{7.41,9.95},{6.73,11.04},
                {5.24,12.09},{3.40,12.68},{1.72,13.13},{.56,13.47}};
            int S=40,L=shape.length;
            Point[][] ring=new Point[L][S];
            for(int i=0;i<L;i++)for(int j=0;j<S;j++)ring[i][j]=ring(shape[i][0],shape[i][1],2*Math.PI*j/S,phase);
            for(int i=0;i<L;i++)for(int j=0;j<S;j++){
                int next=(i+1)%L,k=(j+1)%S;
                double ang=2*Math.PI*(j+.5)/S;
                double dr=shape[next][0]-shape[i][0],dy=shape[next][1]-shape[i][1];
                q("inverted_bowl",i<5?DOME:i<8?DOME_LIP:DOME_UNDER,ring[i][j],ring[i][k],ring[next][k],ring[next][j],
                    p(-dy*Math.cos(ang),dr,-dy*Math.sin(ang)));
            }
        }
        Vertex crownUV(Point p,int j,int i) {
            return new Vertex(p,(.5+127*j/40.)/128,(48.5+31.*i/8.)/128);
        }
        void mantle() {
            double[][] profile={{1.38,2.62},{2.42,3.40},{3.60,4.70},{4.29,6.20},{4.31,7.86},{3.78,9.60},{2.62,11.49},{.71,14.48}};
            int S=40,L=profile.length;
            Point[][] ring=new Point[L][S];
            for(int i=0;i<L;i++)for(int j=0;j<S;j++) {
                double t=Math.PI*2*j/S;
                double r=profile[i][0]*(1+.026*Math.sin(6*t+.21*i));
                ring[i][j]=p(r*Math.cos(t),profile[i][1],r*.89*Math.sin(t));
            }
            for(int i=0;i<L-1;i++)for(int j=0;j<S;j++){
                int k=(j+1)%S;
                double a=2*Math.PI*(j+.5)/S;
                q("middle_mantle",MANTLE,ring[i][j],ring[i][k],ring[i+1][k],ring[i+1][j],p(Math.cos(a),0,Math.sin(a)));
            }
            for(int i:new int[]{0,L-1})for(int j=0;j<S;j++){
                Point a=ring[i][j],b=ring[i][(j+1)%S];
                tri("middle_mantle",MANTLE,uv(p(0,profile[i][1],0),MANTLE,.5,.5),uv(a,MANTLE,.05,.05),uv(b,MANTLE,.95,.95),Y.mul(i==0?-1:1));
            }
        }
        // The crown geometry is a regular closed ellipsoidal surface. The eye-shaped stripe exists only in its UV color.
        void crown(double phase) {
            double[][] shape={{.53,14.09},{1.24,14.47},{2.60,15.15},{3.29,16.08},{3.67,17.30},{3.44,18.73},{2.73,19.93},{1.62,20.80},{.27,21.20}};
            int S=40,L=shape.length; Point[][] ring=new Point[L][S];Point[] ctr=new Point[L];
            for(int i=0;i<L;i++) {
                ctr[i]=p(.12*i/8.*Math.sin(phase+.55),shape[i][1],-.105*Math.sin(i*Math.PI/8));
                for(int j=0;j<S;j++) {
                    double t=2*Math.PI*j/S,r=shape[i][0]*(1+.024*Math.cos(3*t+.21*i));
                    ring[i][j]=ctr[i].add(p(r*Math.cos(t),0,r*.958*Math.sin(t)));
                }
            }
            for(int i=0;i<L-1;i++)for(int j=0;j<S;j++){
                int k=(j+1)%S;var a=crownUV(ring[i][j],j,i);var b=crownUV(ring[i][k],j+1,i);
                var c=crownUV(ring[i+1][k],j+1,i+1);var d=crownUV(ring[i+1][j],j,i+1);
                double yaw=2*Math.PI*(j+.5)/S, dr=shape[i+1][0]-shape[i][0],dy=shape[i+1][1]-shape[i][1];
                Point normal=p(dy*Math.cos(yaw),-dr,dy*Math.sin(yaw));
                tri("large_top_ball",CROWN_STRIPE_UV,a,b,c,normal);tri("large_top_ball",CROWN_STRIPE_UV,a,c,d,normal);
            }
            for(int i:new int[]{0,L-1})for(int j=0;j<S;j++){
                int k=(j+1)%S;
                tri("large_top_ball",CROWN,uv(ctr[i],CROWN,.5,.5),uv(ring[i][j],CROWN,.15,.2),uv(ring[i][k],CROWN,.85,.8),Y.mul(i==0?-1:1));
            }
        }
    }
    private static void bodyEyes(B b) {
        for(int n=0;n<2;n++)for(int j=0;j<(n==0?8:9);j++) {
            double yaw=2*Math.PI*j/(n==0?8.:9.)+.18+n*.31;
            Point normal=p(Math.cos(yaw),0,Math.sin(yaw));
            double y=n==0?5.66:7.27,r=n==0?3.86:4.10;
            Point root=p(r*normal.x,y,r*.89*normal.z);
            String id="mantle_true_eye_"+n+"_"+j;
            b.tube(id,new Point[]{root,root.add(normal.mul(.12)),root.add(normal.mul(.29)),root.add(normal.mul(.37)),root.add(normal.mul(.389))},
                new double[]{.103,.221,.219,.125,.057},new double[]{.099,.197,.185,.119,.054},Y,8,(i,k)->i<2?PIP:i==2?LENS:PUPIL);
            b.eyes.add(new Eye(id,root,root.add(normal.mul(.36)),"mantle"));
        }
    }
    private static void filament(B b,int j,double phase) {
        double yaw=Math.PI*2*j/11+.37,x=Math.cos(yaw),z=Math.sin(yaw),sw=.15*Math.sin(phase+j*.58);
        double depth=.82+.25*Math.cos(j*2);
        Point[] s={p(1.70*x,3.17,1.58*z),p(2.00*x,2.64,1.84*z),p(2.10*x+sw,1.94,1.88*z),p(2.21*x+1.68*sw,.99*depth,2.01*z),
            p(2.39*x+2.1*sw,.21-.78*depth,2.09*z),p(2.63*x+2.44*sw,-1.01-depth,2.24*z)};
        double[] r={.091,.086,.077,.061,.048,.028};
        b.tube("underwater_fine_filament_"+j,s,r,r,Z,6,(i,k)->FILAMENT);
    }
    private static void arm(B b,int j,int count,double phase) {
        String id="tendril_"+j;
        double yaw=Math.PI*2*j/count+.19,radX=Math.cos(yaw),radZ=Math.sin(yaw);
        double sideX=Math.cos(yaw+Math.PI*.5),sideZ=Math.sin(yaw+Math.PI*.5);
        double s=Math.sin(phase+j*.83),z=Math.cos(phase+.57*j);
        double r0=2.87,y0=5.26+.16*Math.sin(j*2),tipY=1.42+.47*Math.sin(j*1.3)+.26*s;
        double[] rr={r0,3.43,4.37,5.28,5.92,6.24,6.34,6.50};
        double[] y={y0,4.85,4.22+.09*s,3.50+.14*s,2.75+.21*s,2.10+.25*s,tipY+.27,tipY};
        Point[] st=new Point[y.length];
        for(int k=0;k<st.length;k++) {
           double lat=(k/7.)*(.48*Math.sin(j*1.7)+.54*z)+(k/7.)*(k/7.)*.52*s;
           st[k]=p(radX*rr[k]+sideX*lat,y[k],radZ*rr[k]+sideZ*lat);
        }
        double[] rx={.40,.39,.33,.27,.221,.166,.118,.09};
        b.tube(id,st,rx,rx,Y,8,(i,k)->TENDRIL);
        Point tip=st[st.length-1], out=p(radX,0,radZ),eyepip=tip.add(out.mul(.14));
        if(j==0||j==2||j==5){
            Point join=st[st.length-2].mul(.76).add(tip.mul(.24));
            b.tube("terminal_true_eye_"+j,new Point[]{join,tip.add(out.mul(.05)),tip.add(out.mul(.22)),tip.add(out.mul(.37)),tip.add(out.mul(.41))},
                new double[]{.10,.27,.278,.195,.084},new double[]{.105,.26,.264,.18,.081},Y,10,(i,k)->i==0?PIP:i==3?PUPIL:LENS);
            b.eyes.add(new Eye("terminal_true_eye_"+j,join,eyepip,"some_arm_ends"));
        }
        b.arms.add(new Arm(id,List.of(st),eyepip));
    }
    private static Point place(Point q,double pch,double rll,double dy) {
        double y=q.y-4.25,z=q.z,x=q.x;
        double y1=Math.cos(pch)*y-Math.sin(pch)*z,z1=Math.sin(pch)*y+Math.cos(pch)*z;
        return p(Math.cos(rll)*x-Math.sin(rll)*y1,4.25+dy+Math.sin(rll)*x+Math.cos(rll)*y1,z1);
    }
    private static Vertex mount(Vertex v,double p,double r,double d) {return new Vertex(place(v.p,p,r,d),v.u,v.v);}
    /** A reversible visual swaying study. It does not drive entity movement, buoyancy or surface rules. */
    public static Mesh atSeconds(double seconds) {
        if(!Double.isFinite(seconds))throw new IllegalArgumentException("invalid pose time");
        double phase=2*Math.PI*(seconds%STUDY_CYCLE)/STUDY_CYCLE;
        var a=new B();a.dome(phase);a.mantle();a.crown(phase);bodyEyes(a);
        for(int i=0;i<11;i++)filament(a,i,phase);
        for(int i=0;i<7;i++)arm(a,i,7,phase);
        double p=.062*Math.cos(phase+.40),r=.082*Math.sin(phase),y=.39*Math.sin(phase+.51);
        var triangles=a.t.stream().map(q->new Triangle(q.part,q.material,mount(q.a,p,r,y),mount(q.b,p,r,y),mount(q.c,p,r,y))).toList();
        var arms=a.arms.stream().map(q->new Arm(q.id,q.stations.stream().map(v->place(v,p,r,y)).toList(),place(q.trueEyeCenter,p,r,y))).toList();
        var eyes=a.eyes.stream().map(q->new Eye(q.id,place(q.base,p,r,y),place(q.center,p,r,y),q.site)).toList();
        return new Mesh(triangles,arms,eyes);
    }
    public static void emitTriangles(Mesh mesh,SurfaceSink sink){for(var t:mesh.triangles)sink.triangle(t.part,t.material,t.a,t.b,t.c);}
}
