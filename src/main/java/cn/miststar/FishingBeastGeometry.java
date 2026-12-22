package cn.miststar;
import java.util.ArrayList;
import java.util.List;

public final class FishingBeastGeometry {
    private FishingBeastGeometry(){}
    public static final int ATLAS=256,SIDES=8,SEGMENTS=7,STEPS=4;
    public static final int U=8,V=220,SPAN=196,BAND=24, TIP_U=210,TIP_V=220,TIP_W=22,TIP_H=24;
    public static final float SCALE=.82f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record Vec(double x,double y,double z){
        public Vec plus(Vec v){return new Vec(x+v.x,y+v.y,z+v.z);}
        public Vec minus(Vec v){return new Vec(x-v.x,y-v.y,z-v.z);}
        public Vec mul(double f){return new Vec(x*f,y*f,z*f);}
        public double dot(Vec v){return x*v.x+y*v.y+z*v.z;}
        public Vec cross(Vec v){return new Vec(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        public double mag(){return Math.sqrt(dot(this));}
        public Vec normalized(){if(mag()<1e-8)throw new IllegalStateException("Degenerate vector");return mul(1/mag());}
    }
    public record Point(Vec p,float u,float v){}
    public record Quad(String mat,Point a,Point b,Point c,Point d){}
    public record Tail(List<Vec> joints,List<Vec> axes){}
    private static final class Builder{
        final List<Box> boxes=new ArrayList<>();
        final List<Section> parts=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int dw=2*(w+d),dh=h+d,px=-1,py=218;
            for(int i=1;i+dw<ATLAS;i++){
                int hh=1;
                for(int j=i;j<=i+dw;j++)hh=Math.max(hh,sky[j]);
                if(hh<py){px=i;py=hh;}
            }
            if(px<0||py+dh>218)throw new IllegalStateException("Opaque material atlas overflow");
            for(int i=px;i<=px+dw;i++)sky[i]=py+dh+1;
            boxes.add(new Box(mat,px,py,x,y,z,w,h,d));
        }
        void pair(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s>0?x:-x-w,y,z,w,h,d);}
        void end(String id,String parent,float x,float y,float z,int s){parts.add(new Section(id,parent,x,y,z,s,List.copyOf(boxes)));boxes.clear();}
    }
    static List<Section> build(){
        var b=new Builder();
        // Low stocky hided quadruped; horns, neck ornaments and manufactured gear are absent.
        b.box("back",-6.5f,-6.5f,-9.5f,13,11,20);
        b.box("shoulder",-7.0f,-4.85f,-11.45f,14,11,10);
        b.box("ridge",-5.5f,-7.6f,-7.15f,11,4,13);
        b.box("brisket",-5.5f,2.3f,-10.8f,11,6,13);
        b.box("belly",-5.7f,3.65f,-5.75f,11,5,15);
        b.box("rump",-6.1f,-4.2f,4.70f,12,10,10);
        b.box("rumpTop",-4.9f,-5.5f,7.60f,10,7,8);
        b.box("tailSeat",-2.75f,-3.1f,13.25f,6,5,4);
        for(int s:new int[]{-1,1}){
            b.pair(s,"flank",4.61f,-2.12f,-4.05f,2,7,14);
            b.pair(s,"frontHaunch",4.85f,-2.75f,-9.15f,2,9,7);
            b.pair(s,"hindHaunch",4.40f,-2.75f,5.3f,2,8,7);
        }
        b.end("body","",0,0,0,0);
        b.box("neck",-4.4f,-3.73f,-4.05f,9,8,7);
        b.box("dewlap",-3.2f,.3f,-5.8f,7,6,7);
        b.box("skull",-3.97f,-4.9f,-7.9f,8,7,7);
        b.box("brow",-3.2f,-5.35f,-7.45f,7,3,5);
        b.box("muzzle",-3.07f,-1.90f,-10.75f,6,4,5);
        b.box("lowerMuzzle",-2.61f,.53f,-10.52f,5,3,5);
        b.box("nose",-2.12f,-1.84f,-11.05f,4,2,2);
        b.box("jaw",-3.45f,1.58f,-7.98f,7,3,5);
        for(int s:new int[]{-1,1}){
            b.pair(s,"cheek",2.87f,-2.37f,-6.32f,2,5,5);
            b.pair(s,"eye",3.91f,-2.8f,-6.95f,1,2,3);
            b.pair(s,"pinna",3.25f,-4.24f,-2.34f,3,2,3);
            b.pair(s,"pinnaEnd",5.06f,-4.31f,-1.58f,2,1,2);
        }
        b.end("head","body",0,-.65f,-10.3f,0);
        for(int s:new int[]{-1,1}){
            String side=s<0?"_l":"_r";
            b.pair(s,"frontUpper",-2.29f,-1.22f,-2.52f,5,8,5);
            b.pair(s,"frontKnee",-1.75f,3.65f,-2.0f,4,4,5);
            b.end("front_upper"+side,"body",s*4.65f,3.0f,-6.90f,s);
            b.pair(s,"frontAnkle",-1.33f,-1.25f,-1.50f,3,7,3);
            b.pair(s,"footPad",-1.66f,4.32f,-2.7f,4,3,4);
            b.pair(s,"foreDigit",-1.35f,6.15f,-3.55f,3,1,3);
            b.end("front_lower"+side,"front_upper"+side,0,6.79f,.17f,s);
            b.pair(s,"hindUpper",-2.55f,-1.82f,-2.92f,5,8,6);
            b.pair(s,"hindKnee",-1.55f,3.70f,-1.65f,4,3,4);
            b.end("hind_upper"+side,"body",s*4.6f,2.51f,8.55f,s);
            b.pair(s,"hindAnkle",-1.50f,-1.27f,-1.42f,3,7,4);
            b.pair(s,"footPad",-1.68f,4.34f,-2.85f,4,3,4);
            b.pair(s,"foreDigit",-1.35f,6.20f,-3.75f,3,1,3);
            b.end("hind_lower"+side,"hind_upper"+side,0,7.26f,.55f,s);
        }
        return List.copyOf(b.parts);
    }
    public static final List<Section> SECTIONS=build();
    static float f(double v){return (float)v;}
    static double sat(float f){return Math.max(0,Math.min(1,f));}
    static double mix(double s,double a,double b){return a+(b-a)*s;}
    public static Vec rot(Vec v,double r){
        return new Vec(v.x,Math.cos(r)*v.y-Math.sin(r)*v.z,Math.sin(r)*v.y+Math.cos(r)*v.z);
    }
    static double pitch(double a){return a*1.241;}
    static double front(double a){return -.012*a;}
    static double hUpper(double a){return .01+.95*a;}
    static double hLower(double a){return -.01-1.54*a;}
    static double rootY(double a){
        var upper=rot(new Vec(0,3,-6.9),pitch(a));
        var lower=upper.plus(rot(new Vec(0,6.79,.17),front(a)));
        double sole=Double.NEGATIVE_INFINITY;
        var sample=SECTIONS.stream().filter(s->s.id.equals("front_lower_l")).findFirst().orElseThrow();
        for(var b:sample.boxes)for(double y:new double[]{b.y,b.y+b.h})for(double z:new double[]{b.z,b.z+b.d})sole=Math.max(sole,lower.plus(rot(new Vec(0,y,z),front(a))).y);
        return -sole;
    }
    public static Pose pose(Section s,float age,float inverted){
        double a=sat(inverted),body=pitch(a),hind=hUpper(a),t=hLower(a);
        float x=s.x,y=s.y,z=s.z;
        return switch(s.id){
            case "body" -> new Pose(0,f(rootY(a)),0,f(body),0,0);
            case "head" -> new Pose(x,y,z,f(-.1-.71*a),0,0);
            case "front_upper_l","front_upper_r" -> new Pose(x,y,z,f(front(a)-body),0,0);
            case "front_lower_l","front_lower_r" -> new Pose(x,y,z,0,0,0);
            case "hind_upper_l","hind_upper_r" -> new Pose(x,y,z,f(hind-body),0,0);
            default -> new Pose(x,y,z,f(t-hind),0,0);
        };
    }
    public static Vec tailRoot(float invert){
        double a=sat(invert);
        return rot(new Vec(0,-1.1,14.1),pitch(a)).plus(new Vec(0,rootY(a),0));
    }
    private static final double[] length={7,7.4,7.5,7.4,6.3,6.1,5.2};
    private static final double[] neutral={-13,-8,12,22,31,29,-16};
    private static final double[] tilted={13,29,55,74,80,86,100};
    private static final double[] radius={2.26,1.95,1.62,1.39,1.16,.97,.76,.57};
    public static final double[] stations={0,.14,.29,.88,1};
    private static final double[] nodes={.96,1.155,1.065,.904,.96};
    private static final double[] dipping={-27,-12,21,48,72,84,65};
    private static final double[] lifting={-41,-47,-49,-43,-39,-24,-2};
    public static Tail chain(float age,float inverted,float sway){ return chain(age,inverted,sway,0,0); }
    public static Tail chain(float age,float inverted,float sway,float cast,float snap){
        double a=sat(inverted),g=sat(sway),q=age*2*Math.PI/76;
        var joints=new ArrayList<Vec>();var axes=new ArrayList<Vec>();
        joints.add(tailRoot(inverted));
        for(int i=0;i<SEGMENTS;i++){
            double p=Math.toRadians(mix(sat(snap),mix(sat(cast),mix(a,neutral[i],tilted[i]),dipping[i]),lifting[i])+(1.4+.275*i)*g*Math.cos(q-.43*i-1.4*a));
            double yaw=mix(a,-.09,-.13)+.052*(i-1)+(.032+.015*i)*g*Math.sin(q-.45*i);
            Vec d=new Vec(Math.sin(yaw)*Math.cos(p),Math.sin(p),Math.cos(yaw)*Math.cos(p));
            axes.add(d);joints.add(joints.get(i).plus(d.mul(length[i])));
        }
        return new Tail(List.copyOf(joints),List.copyOf(axes));
    }
    private static Vec tangent(Tail s,int i,int k){
        Vec dir=s.axes.get(i);
        if(k==0&&i>0)return dir.plus(s.axes.get(i-1)).normalized();
        if(k==STEPS&&i+1<SEGMENTS)return dir.plus(s.axes.get(i+1)).normalized();
        return s.axes.get(i);
    }
    public static Vec skin(Tail s,int i,int j,int k){
        double t=stations[j];var d=tangent(s,i,j);
        double r=nodes[j]*mix(t,radius[i],radius[i+1]);
        var p=s.joints.get(i).plus(s.joints.get(i+1).minus(s.joints.get(i)).mul(t));
        return circle(p,d,r,k);
    }
    static Vec circle(Vec p,Vec d,double r,int k){
        var a=new Vec(1,0,0);var u=a.minus(d.mul(a.dot(d))).normalized();var v=d.cross(u).normalized();
        double m=k*Math.PI*2/SIDES;
        return p.plus(u.mul(Math.cos(m)*r)).plus(v.mul(Math.sin(m)*r*.89));
    }
    static Point pt(Vec p,double u,double v){return new Point(p,f(u/ATLAS),f(v/ATLAS));}
    public static List<Quad> tail(float age,float inverted,float sway){
        return tail(age,inverted,sway,0,0);
    }
    public static List<Quad> tail(float age,float inverted,float sway,float cast,float snap){
        var s=chain(age,inverted,sway,cast,snap);var out=new ArrayList<Quad>();
        for(int i=0;i<SEGMENTS;i++)for(int j=0;j<STEPS;j++)for(int k=0;k<SIDES;k++){
            double a=U+(i+stations[j])*(SPAN/(double)SEGMENTS),b=U+(i+stations[j+1])*(SPAN/(double)SEGMENTS);
            double c=V+k*BAND/(double)SIDES,d=V+(k+1)*BAND/(double)SIDES;
            out.add(new Quad("tail",pt(skin(s,i,j,k),a,c),pt(skin(s,i,j,k+1),a,d),pt(skin(s,i,j+1,k+1),b,d),pt(skin(s,i,j+1,k),b,c)));
        }
        var base=s.joints.get(SEGMENTS);var d=s.axes.get(SEGMENTS-1);
        var seed=new Vec(1,0,0);var u=seed.minus(d.mul(seed.dot(d))).normalized();var w=d.cross(u).normalized();
        // Small naturally recurved distal feature. Skin continuity, closed tip, no hardware or castable action.
        var points=List.of(base,base.plus(d.mul(1.23)).plus(w.mul(.18)),
            base.plus(d.mul(1.98)).plus(w.mul(.76)),base.plus(d.mul(1.51)).plus(w.mul(1.14)),base.plus(d.mul(.96)).plus(w.mul(1.22)));
        var thickness=new double[]{.96*radius[SEGMENTS],.448,.324,.186,.0};
        var ends=new ArrayList<Vec>();ends.add(d);
        for(int i=1;i<4;i++)ends.add(points.get(i+1).minus(points.get(i-1)).normalized());
        ends.add(points.get(4).minus(points.get(3)).normalized());
        for(int i=0;i<4;i++)for(int k=0;k<SIDES;k++){
            double a=TIP_U+i*TIP_W/4.0,b=TIP_U+(i+1)*TIP_W/4.0,c=TIP_V+k*TIP_H/(double)SIDES,e=TIP_V+(k+1)*TIP_H/(double)SIDES;
            var P=circle(points.get(i),ends.get(i),thickness[i],k);var Q=circle(points.get(i),ends.get(i),thickness[i],k+1);
            var R=circle(points.get(i+1),ends.get(i+1),thickness[i+1],k+1);var S=circle(points.get(i+1),ends.get(i+1),thickness[i+1],k);
            out.add(new Quad("tip",pt(P,a,c),pt(Q,a,e),pt(R,b,e),pt(S,b,c)));
        }
        return List.copyOf(out);
    }
}
