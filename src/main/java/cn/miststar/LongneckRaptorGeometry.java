package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Offline-safe local geometry. +Y down, front = -Z. Positions in model pixels, angles in radians. */
public final class LongneckRaptorGeometry {
    private LongneckRaptorGeometry() {}
    public static final int ATLAS=256;
    public static final float SCALE=.47f;
    public static final int SIDES=10, SPANS=10;
    public static final int NECK_U=12,NECK_V=219,NECK_W=128,NECK_H=30;
    public static final int MOUTH_U=158,MOUTH_V=221,MOUTH_TILE=8;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll) {}
    public record Vec(double x,double y,double z) {
        public Vec plus(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec minus(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(double m){return new Vec(x*m,y*m,z*m);}
        public double dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec unit(){double l=len();if(l<1e-8)throw new IllegalStateException("Degenerate direction");return mul(1/l);}
    }
    public record Point(Vec p,float u,float v) {}
    public record Quad(String mat,Point a,Point b,Point c,Point d) {}
    public record Neck(Vec origin,Vec controlA,Vec controlB,Vec head) {
        public Vec at(double q){
            double h=1-q;
            return origin.mul(h*h*h).plus(controlA.mul(3*h*h*q)).plus(controlB.mul(3*h*q*q)).plus(head.mul(q*q*q));
        }
        public Vec tan(double q){
            double h=1-q;
            return controlA.minus(origin).mul(3*h*h).plus(controlB.minus(controlA).mul(6*h*q)).plus(head.minus(controlB).mul(3*q*q));
        }
    }
    static double sat(float f){return Math.max(0,Math.min(f,1));}
    static double phase(float age){return age*(Math.PI*2/11.0);}
    static float f(double a){return (float)a;}
    static Vec shift(Pose q){return new Vec(q.x,q.y,q.z);}
    static Vec rot(Vec v,Pose q){
        double a=Math.cos(q.pitch),b=Math.sin(q.pitch),c=Math.cos(q.yaw),d=Math.sin(q.yaw),e=Math.cos(q.roll),f=Math.sin(q.roll);
        double x=v.x,y=a*v.y-b*v.z,z=b*v.y+a*v.z;
        double xx=c*x+d*z,zz=-d*x+c*z;
        return new Vec(e*xx-f*y,f*xx+e*y,zz);
    }
    static Vec into(Vec v,Pose q){return rot(v,q).plus(shift(q));}
    private static final class Builder {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] heights=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int su=2*(w+d),sv=h+d,u=-1,v=217;
            for(int i=1;i+su<ATLAS;i++){
                int t=1;for(int j=i;j<=i+su;j++)t=Math.max(t,heights[j]);
                if(t<v){u=i;v=t;}
            }
            if(u<0||v+sv>217)throw new IllegalArgumentException("Geometry exceeded body atlas partition");
            for(int j=u;j<=u+su;j++)heights[j]=v+sv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void pair(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s<0?-x-w:x,y,z,w,h,d);}
        void extend(int i,int s,float dx,float dy,float dz){
            Box b=boxes.get(i);
            boxes.add(new Box(b.material,b.u,b.v,b.x+s*dx,b.y+dy,b.z+dz,b.w,b.h,b.d));
        }
        void end(String id,String p,float x,float y,float z,int s){
            if(id.startsWith("wing_")){
                for(int i=0;i<2;i++){
                    extend(4,s,4.65f+i*4.72f,.06f*i,.6f*i);
                    extend(5,s,4.2f+i*4.5f,.08f*i,.64f*i);
                    extend(3,s,4.3f+i*4.32f,.14f*i,.69f*i);
                }
            }else if(id.startsWith("wrist_")){
                x+=s*10.6f;z+=1.12f;
                for(int i=0;i<3;i++){
                    extend(2,s,4.58f+i*4.6f,.04f+i*.06f,.22f+i*.45f);
                    extend(3,s,4.4f+i*4.2f,.04f+i*.06f,.50f+i*.51f);
                    extend(6,s,5.61f+i*4.3f,.02f-i*.048f,1.6f+i*.23f);
                }
                extend(5,s,15.6f,-.08f,-2.26f);
                extend(4,s,14.6f,.015f,.57f);
                extend(4,s,12.25f,.21f,2.58f);
            }
            sections.add(new Section(id,p,x,y,z,s,List.copyOf(boxes)));boxes.clear();
        }
    }
    static List<Section> make(){
        var b=new Builder();
        // Dovetailed rump, scalloped oval torso with dense mantle and chest feathers.
        b.box("back",-4.6f,-3.9f,-6.7f,9,6,14); b.box("mantle",-3.55f,-5.45f,-5,7,4,11);
        b.box("crownSaddle",-2.65f,-5.75f,-6.65f,5,3,6);
        b.box("chest",-4,-.9f,-7.75f,8,5,10);
        b.box("bib",-3.4f,-2.46f,-8.45f,7,5,5);
        b.box("belly",-3.38f,2.47f,-4.9f,7,4,9);
        b.box("rump",-3.25f,-2.85f,5.71f,7,6,5);
        b.box("rump",-2.48f,-1.53f,9.1f,5,4,3);
        for(int s:new int[]{-1,1}) b.pair(s,"shoulder",3.27f,-2.85f,-5.1f,2,4,6);
        b.end("body","",0,-12.5f,0,0);
        b.box("skull",-2.64f,-2.65f,-4.38f,5,5,7);
        b.box("nape",-2.47f,-3.1f,-1.8f,5,2,5);
        b.box("crown",-1.68f,-3.48f,-3.4f,3,2,5);
        b.box("gular",-1.97f,.82f,-4.23f,4,2,4);
        b.box("muzzle",-1.61f,-1.45f,-4.83f,3,3,2);
        b.box("brow",-1.61f,-2.54f,-4.1f,3,2,4);
        for(int s:new int[]{-1,1}){
            b.pair(s,"cheek",1.90f,-1.35f,-4.15f,1,3,5);
            b.pair(s,"eye",2.0f,-1.88f,-3.95f,1,2,3);
            b.pair(s,"brow",2.02f,-2.30f,-3.95f,1,1,4);
        }
        b.end("head","body",0,0,0,0);
        for(int s:new int[]{-1,1}){
            String suffix=s<0?"_l":"_r";
            // The small cephalic wings are independently rooted behind the eyes.
            b.pair(s,"fanBase",-.83f,-.37f,-1.31f,3,1,4);
            b.pair(s,"fanMid",1.35f,-.28f,-1.03f,4,1,2);
            b.pair(s,"fanPale",4.13f,-.22f,-.77f,3,1,2);
            b.pair(s,"fanDark",2.24f,.06f,1.1f,4,1,2);
            b.pair(s,"fanDark",3.16f,.02f,2.11f,2,1,2);
            b.end("head_fan"+suffix,"head",s*2.564f,-1.1f,.45f,s);
            b.pair(s,"covert",-.87f,-1.65f,-2.93f,8,3,9);
            b.pair(s,"wingBar",.16f,-1.87f,-2.20f,7,2,5);
            b.pair(s,"secondary",1.54f,-.1f,4.65f,6,2,5);
            b.pair(s,"secondary",4.37f,-.52f,3.28f,5,2,5);
            b.pair(s,"covert",6.07f,-1.12f,-1.4f,5,3,7);
            b.pair(s,"wingBar",7.18f,-1.28f,.39f,3,2,4);
            b.end("wing"+suffix,"body",s*4.52f,-2.64f,-3.86f,s);
            b.pair(s,"tipCovert",-1.06f,-.95f,-1.61f,6,2,5);
            b.pair(s,"remige",2.38f,-.64f,-.83f,5,2,4);
            b.pair(s,"remige",4.94f,-.67f,.52f,5,1,3);
            b.pair(s,"remige",7.05f,-.50f,1.62f,5,1,3);
            b.pair(s,"tip",9.37f,-.46f,3.17f,4,1,2);
            b.pair(s,"tip",10.94f,-.38f,4.58f,3,1,2);
            b.pair(s,"secondary",4.04f,-.10f,3.42f,6,1,3);
            b.pair(s,"secondary",2.41f,.02f,4.96f,5,1,3);
            b.pair(s,"secondary",.11f,.16f,4.89f,4,1,4);
            b.end("wrist"+suffix,"wing"+suffix,s*8.18f,-.23f,1.22f,s);
            b.box("thigh",-1.08f,-2.1f,-1.45f,2,4,3);
            b.box("leg",-.47f,.15f,-.44f,1,5,1);
            b.box("toe",-.50f,4.15f,-2.85f,1,1,4);
            b.pair(s,"toe",.35f,4.15f,-1.94f,1,1,3);
            b.pair(-s,"toe",.24f,4.15f,-1.64f,1,1,3);
            b.box("lefttoe",-.45f,4.16f,.5f,1,1,2);
            b.end("foot"+suffix,"body",s*2.62f,7.34f,1.69f,s);
        }
        b.box("tailBase",-2.91f,-1.1f,-1.4f,6,2,7);
        b.box("tailDark",-1.25f,-.40f,3.87f,3,1,8);
        for(int s:new int[]{-1,1}){
            b.pair(s,"tailDark",.92f,-.42f,2.93f,3,1,7);
            b.pair(s,"tailTip",2.25f,-.34f,5.36f,3,1,5);
        }
        b.end("tail","body",0,-.85f,9.8f,0);
        return List.copyOf(b.sections);
    }
    public static final List<Section> SECTIONS=make();
    public static Pose body(float age,float flight){
        double a=sat(flight),q=phase(age);
        return new Pose(0,f(-12.5-a*(3.15+.32*Math.cos(q))),0,f(.08*a+.021*a*Math.sin(q)),0,0);
    }
    /** Cursive neck with changing curvature. Neither flight nor attention has a world/gameplay effect. */
    public static Neck curve(float age,float flight,float attention){
        double a=sat(flight),n=sat(attention),q=phase(age)/3,tuck=sat(-attention);
        double s=Math.sin(q),c=Math.cos(q);
        return new Neck(new Vec(0,-2.25,-5.5),
            new Vec((.1+.65*n)*s,-8.8+1.4*a,-23.5-3.2*a+9*tuck),
            new Vec((.38+2.7*n)*s,-28+11.5*a+.52*c+3*tuck,2.05-9.9*a-6*n),
            new Vec((.60+4.15*n)*s,-26.1+11.3*a-.55*n+.67*c+1.5+3*tuck,-15.7-10.4*a-3.7*n+8*tuck));
    }
    public static Pose head(float age,float flight,float attention){
        var q=curve(age,flight,attention).head;
        double a=sat(flight),n=sat(attention),p=phase(age)/3;
        return new Pose(f(q.x),f(q.y),f(q.z),f(.075+.34*a+.105*n*Math.cos(p)),f(-(.092+.27*n)*Math.sin(p)),f(.075*n*Math.sin(p)));
    }
    public static Pose pose(Section s,float age,float flight,float attention,float fan){
        var a=sat(flight);var n=sat(attention);var k=sat(fan);var q=phase(age);
        var x=s.x;var y=s.y;var z=s.z;int side=s.side;
        return switch(s.id){
          case "body" -> body(age,flight);
          case "head" -> head(age,flight,attention);
          case "head_fan_l","head_fan_r" -> new Pose(x,y,z,f(.06+.075*k*Math.cos(q*.5)),
              f(side*(-.50+.78*k+.055*k*Math.sin(q*.5))),f(side*(.04+.21*k*(.7+.30*Math.sin(q*.5)))));
          case "wing_l","wing_r" -> new Pose(x,y,z,f(-.41*(1-a)-.09*a),
              f(side*(-1.52*(1-a)-.19*a+.07*a*Math.cos(q))),
              f(side*(.49*(1-a)+(-.05+.28*Math.sin(q))*a)));
          case "wrist_l","wrist_r" -> new Pose(x,y,z,f(.035*a),
              f(side*(-.48*(1-a)-.27*a+.15*a*Math.cos(q))),
              f(side*(.06*(1-a)+.084*a*Math.sin(q-.51))));
          case "tail" -> new Pose(x,y,z,f(-.09-.14*a+.025*Math.sin(q*.5)*a),f(-.095*n*Math.sin(q/3)),0);
          default -> new Pose(x,f(y-3.2*a),f(z+2.1*a),f(-.69*a),0,0);
        };
    }
    static Pose fold(Section s,Pose original,float amount){
        if(amount<=0 || !(s.id.startsWith("wing_") || s.id.startsWith("wrist_")))return original;
        float side=s.side;
        Pose folded=s.id.startsWith("wing_")?new Pose(s.x,s.y,s.z,-.13f,-1.5f*side,.12f*side)
                :s.id.startsWith("wrist_")?new Pose(s.x,s.y,s.z,.06f,.28f*side,-.16f*side):original;
        float m=1-amount;
        return new Pose(s.x,s.y,s.z,original.pitch*m+folded.pitch*amount,original.yaw*m+folded.yaw*amount,original.roll*m+folded.roll*amount);
    }
    static float foldScale(Section s,float amount){
        return 1-amount*(s.id.startsWith("wing_")?.54f:s.id.startsWith("wrist_")?.53f:0f);
    }
    public static double width(double t){return 1.76+1.06*Math.pow(1-t,3)+.25*Math.pow(t,4);}
    public static Vec ring(Neck n,double t,int k){
        Vec normal=n.tan(t).unit(),worldX=new Vec(1,0,0);
        Vec right=worldX.minus(normal.mul(normal.dot(worldX))).unit();
        Vec cross=normal.cross(right).unit();
        double a=k*2*Math.PI/SIDES;
        return n.at(t).plus(right.mul(width(t)*Math.cos(a))).plus(cross.mul(width(t)*1.06*Math.sin(a)));
    }
    static Point pt(Vec x,double u,double v){return new Point(x,f(u/ATLAS),f(v/ATLAS));}
    /** Mesh already expressed in model-root (before scale); use the body box pose with the same inputs. */
    public static List<Quad> neck(float age,float flight,float attention){
        var n=curve(age,flight,attention);var b=body(age,flight);var out=new ArrayList<Quad>(SPANS*SIDES);
        for(int i=0;i<SPANS;i++){
            double t=i/(double)SPANS,s=(i+1)/(double)SPANS;
            for(int j=0;j<SIDES;j++){
                double u=NECK_U+t*NECK_W,U=NECK_U+s*NECK_W,v=NECK_V+j*NECK_H/(double)SIDES,V=NECK_V+(j+1)*NECK_H/(double)SIDES;
                out.add(new Quad("neck",pt(into(ring(n,t,j),b),u,v),pt(into(ring(n,t,j+1),b),u,V),
                    pt(into(ring(n,s,j+1),b),U,V),pt(into(ring(n,s,j),b),U,v)));
            }
        }
        return List.copyOf(out);
    }
    static Vec rim(int s,double r,double z){
        double a=s*2*Math.PI/SIDES;return new Vec(r*Math.cos(a),.07+r*.88*Math.sin(a),z);
    }
    static Quad mouthQuad(String m,int id,int k,Vec a,Vec b,Vec c,Vec d,Pose h,Pose body){
        double u=MOUTH_U+MOUTH_TILE*id,v=MOUTH_V+MOUTH_TILE*(k%3);
        return new Quad(m,pt(into(into(a,h),body),u+.28,v+.28),pt(into(into(b,h),body),u+.28,v+7.72),
            pt(into(into(c,h),body),u+7.72,v+7.72),pt(into(into(d,h),body),u+7.72,v+.28));
    }
    public static List<Quad> mouth(float age,float flight,float attention){
        var h=head(age,flight,attention);var o=body(age,flight);var q=new ArrayList<Quad>(4*SIDES);
        for(int i=0;i<SIDES;i++){
            int j=i+1;
            var a=rim(i,1.38,-6.0);var b=rim(j,1.55,-6.15);var c=rim(i,.70,-6.02);var d=rim(j,.68,-6.20);
            var e=rim(i,.68,-5.29);var f=rim(j,.66,-5.37);var mid=new Vec(0,.07,-5.29);
            q.add(mouthQuad("lip_outer",0,i,rim(i,1.58,-4.04),a,b,rim(j,1.58,-4.04),h,o));
            q.add(mouthQuad("lip_rim",1,i,a,c,d,b,h,o));
            q.add(mouthQuad("lip_inner",2,i,c,e,f,d,h,o));
            q.add(mouthQuad("lip_back",3,i,e,mid,f,f,h,o));
        }
        return List.copyOf(q);
    }
}
