package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Arboreal art model, ten two-link digits. Claws belong to the animal, not a tool or mechanic. */
public final class JointclawMonkeyGeometry {
    private JointclawMonkeyGeometry(){}
    public static final int ATLAS=256;
    public static final String ID="jointclaw_monkey";
    public static final float SCALE=.028f;
    public record V(double x,double y,double z){
        public V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        public V sub(V b){return new V(x-b.x,y-b.y,z-b.z);}
        public V scale(double k){return new V(x*k,y*k,z*k);}
        public double dot(V b){return x*b.x+y*b.y+z*b.z;}
        public double len(){return Math.sqrt(dot(this));}
    }
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,int index,String kind,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    public record Chain(V anchor,V joint,V end){}
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Section> tree=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void add(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int j=1;for(int k=q;k<=q+du;k++)j=Math.max(j,skyline[k]);
                if(j<v){u=q;v=j;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("atlas overfill");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(String m,int s,float x,float y,float z,int w,int h,int d){add(m,s>0?x:-w-x,y,z,w,h,d);}
        void end(String n,String parent,float x,float y,float z,int s,int k,String kind){
            tree.add(new Section(n,parent,x,y,z,s,k,kind,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.add("coat",-4.72f,-8.41f,-3.13f,9,11,7);
        a.add("mantle",-4.38f,-9.11f,-2.23f,9,4,6);
        a.add("coat",-3.78f,-.87f,-3.42f,8,5,7);
        a.add("coat",-3.01f,1.81f,-2.40f,6,3,5);
        a.add("chest",-3.72f,-7.66f,-4.03f,7,10,5);
        a.add("chest",-2.76f,-3.33f,-4.51f,6,5,4);
        a.add("collar",-3.44f,-9.59f,-2.54f,7,4,5);
        for(int s:new int[]{-1,1}){
            a.side("ruff",s,3.38f,-7.95f,-1.98f,2,4,4);
            a.side("ruff",s,3.30f,-5.42f,1.80f,1,3,3);
        }
        a.end("body","",0,0,0,0,0,"body");

        a.add("head",-4.07f,-3.89f,-3.66f,8,7,7);
        a.add("crown",-3.42f,-4.95f,-3.41f,7,3,6);
        a.add("crown",-2.47f,-5.48f,-2.51f,5,2,5);
        a.add("face",-3.32f,-2.44f,-4.17f,7,5,3);
        a.add("muzzle",-2.61f,.48f,-4.98f,5,3,3);
        a.add("muzzle",-1.93f,1.61f,-5.31f,4,2,3);
        a.add("nose",-.83f,.76f,-5.48f,2,1,1);
        for(int s:new int[]{-1,1}){
            a.side("ruff",s,3.14f,-3.79f,-2.90f,1,4,4);
            a.side("ear",s,3.43f,-1.81f,.08f,2,4,2);
            a.side("ear",s,4.28f,-1.26f,.35f,1,3,2);
            a.side("ear_tip",s,4.54f,-.75f,-.05f,1,2,1);
            a.side("eye_ring",s,.59f,-2.89f,-4.54f,3,3,1);
            a.side("eye",s,.93f,-2.41f,-4.78f,2,2,1);
        }
        a.end("head","body",0,-9.49f,-1.43f,0,0,"head");

        for(int s:new int[]{-1,1}){
            String q=s<0?"_n":"_p";
            a.add("mantle",-1.53f,-.49f,-1.27f,3,4,3);
            a.add("coat",-1.20f,2.32f,-.95f,2,4,2);
            a.add("joint",-.92f,5.28f,-.84f,2,2,2);
            a.end("upper_arm"+q,"",0,0,0,s,0,"upper_arm");
            a.add("joint",-.94f,-.44f,-.81f,2,2,2);
            a.add("forearm",-1.01f,1.10f,-.87f,2,4,2);
            a.add("skin",-.72f,4.61f,-.67f,2,2,1);
            a.end("forearm"+q,"",0,0,0,s,0,"forearm");

            a.add("skin",-1.21f,-.38f,-.76f,2,2,2);
            a.add("hand",-2.47f,.90f,-.77f,5,3,2);
            a.add("pad",-1.87f,1.99f,.16f,4,2,1);
            a.add("pad",-1.36f,.62f,.38f,3,2,1);
            a.end("hand"+q,"",0,0,0,s,0,"hand");
            for(int k=0;k<5;k++){
                float x=s*(k-2)*1.12f;
                float L=(k==0?1.79f:k==4?1.88f:2.2f);
                a.add("knuckle",-.48f,-.22f,-.49f,1,1,1);
                a.add("claw_prox",-.47f,.29f,-.46f,1,2,1);
                a.end("digit"+k+q,"hand"+q,x,k==0?2.46f:3.18f,.05f,s,k,"digit");
                a.add("claw_joint",-.44f,-.17f,-.45f,1,1,1);
                a.add("claw_dist",-.42f,.29f,-.41f,1,2,1);
                a.end("claw"+k+q,"digit"+k+q,0,L,0,s,k,"claw");
            }

            a.add("coat",-1.58f,-.43f,-1.61f,3,4,3);
            a.add("coat",-1.11f,2.35f,-1.00f,2,3,2);
            a.add("joint",-.91f,4.39f,-.80f,2,1,2);
            a.end("thigh"+q,"",0,0,0,s,0,"thigh");
            a.add("joint",-.90f,-.34f,-.86f,2,2,2);
            a.add("forearm",-.97f,1.28f,-.81f,2,4,2);
            a.end("shin"+q,"",0,0,0,s,0,"shin");
            a.add("skin",-1.16f,-.64f,-.71f,2,2,2);
            a.add("foot",-1.54f,.34f,-2.89f,3,2,4);
            a.side("pad",s,.89f,.53f,-2.96f,1,2,2);
            a.side("toe",s,-1.31f,.80f,-3.36f,2,1,2);
            a.end("foot"+q,"",0,0,0,s,0,"foot");
        }
        return List.copyOf(a.tree);
    }
    public static final List<Section> SECTIONS=build();
    private static double smooth(float p){
        double t=Float.isFinite(p)?Math.clamp(p,0f,1f):0;
        return t*t*(3-2*t);
    }
    private static double mix(double a,double b,double c){return a+(b-a)*c;}
    private static V root(double c){return new V(0,mix(-7.63,-10.64,c),mix(0,1.08,c));}
    private static Chain solve(V a,V b,double arm,double fore,V outward){
        V reach=b.sub(a);
        double k=reach.len();
        V dir=reach.scale(1/k);
        double across=(arm*arm-fore*fore+k*k)/(2*k);
        V plane=outward.sub(dir.scale(outward.dot(dir)));
        double h=Math.sqrt(Math.max(0,arm*arm-across*across));
        V joint=a.add(dir.scale(across)).add(plane.scale(h/plane.len()));
        return new Chain(a,joint,b);
    }
    public static Chain arm(int s,float p){return arm(s,p,0,0);}
    private static Chain arm(int s,float p,float step,float strike){
        double c=smooth(p);V pelvis=root(c);
        V start=pelvis.add(new V(s*4.28,-7.0,-.49));
        V wrist=new V(s*mix(5.43,s>0?5.43:6.17,c),mix(-3.88,s>0?-20.21:-15.71,c),mix(-6.41,s>0?-7.34f:-7.78f,c));
        // 只移动腕端，再由母体的双节解算保持肘关节相接
        wrist=wrist.add(new V(0,-.95*Math.max(0,-s*step)-6.2*strike,1.34*s*step-4.18*strike));
        return solve(start,wrist,6.77,6.36,new V(s*.92,-.09,.51));
    }
    public static Chain leg(int s,float p){return leg(s,p,0);}
    private static Chain leg(int s,float p,float step){
        double c=smooth(p);V pelvis=root(c);
        V start=pelvis.add(new V(s*2.71,1.18,.48));
        V ankle=new V(s*mix(3.49,4.15,c),mix(-2.25,s>0?-4.31:-5.70,c),mix(-2.61,s>0?-6.48:-7.05,c));
        ankle=ankle.add(new V(0,-1.71*Math.max(0,s*step),-1.68*s*step));
        return solve(start,ankle,5.36,5.36,new V(s*.78,-.31,-.40));
    }
    private static Pose bone(V a,V b,float nominal,float xs,float zs){
        V d=b.sub(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,(float)Math.atan2(d.z,Math.hypot(d.x,d.y)),
            0,(float)Math.atan2(-d.x,d.y),xs,(float)(d.len()/nominal),zs,true);
    }
    /** Two independent artist controls; no chasing, grabbing effects, strikes, throws or world actions. */
    public static Pose pose(Section s,float climb,float grip){
        return pose(s,climb,grip,0,0);
    }
    public static Pose pose(Section s,float climb,float grip,float step,float strike){
        double c=smooth(climb),g=smooth(grip);
        int side=s.side();
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0,sx=1,sy=1,sz=1;
        switch(s.kind()){
            case "body" -> {var a=root(c);x=(float)a.x;y=(float)a.y;z=(float)a.z;}
            case "head" -> {pitch=(float)mix(.034,-.243,c);yaw=(float)(-.11*c);}
            case "upper_arm","forearm","hand" -> {
                var a=arm(side,climb,step,strike);
                if(s.kind().equals("upper_arm"))return bone(a.anchor,a.joint,6.31f,1,1);
                if(s.kind().equals("forearm"))return bone(a.joint,a.end,6.12f,.91f,.93f);
                x=(float)a.end.x;y=(float)a.end.y;z=(float)a.end.z;
                pitch=(float)mix(-1.07-.45*strike,side>0?-2.47:-1.92,c);yaw=(float)(side*mix(.105,.16,c));roll=-.075f*side;
            }
            case "digit" -> {
                int i=s.index();
                pitch=(float)(.12+.51*g+(i==0?.12:0));
                yaw=(float)(side*(i-2)*mix(.098,.070,g));
                roll=(i==0?.13f*side:0);
                sx=.82f;sy=(i==0?.83f:i==4?.90f:1);
                // The distal articulation is parented, so scale compensation isn't applied twice.
                sz=.81f;
            }
            case "claw" -> {
                int i=s.index();pitch=(float)(.18+.62*g+(i==0?.16:0));yaw=(float)(side*(i-2)*.025);
                sx=.88f;sy=i==0?.83f:i==4?.88f:.96f;sz=.84f;
            }
            case "thigh","shin","foot" -> {
                var a=leg(side,climb,step);
                if(s.kind().equals("thigh"))return bone(a.anchor,a.joint,5.28f,1,1);
                if(s.kind().equals("shin"))return bone(a.joint,a.end,5.07f,.88f,.88f);
                x=(float)a.end.x;y=(float)a.end.y;z=(float)a.end.z;
                pitch=(float)mix(.023,-.53,c);yaw=.13f*side;
            }
        }
        return new Pose(x,y,z,pitch,yaw,roll,sx,sy,sz,true);
    }
}
