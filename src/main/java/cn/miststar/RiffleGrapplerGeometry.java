package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Visual-only river arthropod. Local rock plane y=0, -Z forward. */
public final class RiffleGrapplerGeometry {
    private RiffleGrapplerGeometry(){}
    public static final String ID="riffle_grappler";
    public static final int ATLAS=256;
    /** The source says dozens of pairs, never fixes a count. 24 is an asset choice. */
    public static final int LEG_PAIRS=24;
    public static final int WALK=0, TUCK=1, CURRENT=2;
    public static final float SCALE=.0102f,CYCLE=16f;
    public record V(double x,double y,double z){
        public V add(V p){return new V(x+p.x,y+p.y,z+p.z);}
        public V sub(V p){return new V(x-p.x,y-p.y,z-p.z);}
        public V scale(double s){return new V(x*s,y*s,z*s);}
        public double dot(V p){return x*p.x+y*p.y+z*p.z;}
        public double len(){return Math.sqrt(dot(this));}
        public V unit(){return scale(1/len());}
    }
    public static final V ROCK_MARK=new V(14.45,-.22,-4.27);
    public static final V TAIL_SOCKET=new V(.22,.25,8.58);
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,int set,String type,List<Box> boxes,float sx,float sy,float sz){
        public Section(String id,String parent,float x,float y,float z,int side,int set,String type,List<Box> boxes){
            this(id,parent,x,y,z,side,set,type,boxes,1,1,1);
        }
    }
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    /** Independent sample poses anchored on a purely illustrative nominal rock plane. */
    public record Leg(V root,V knee,V ankle,V tip,boolean planted){}
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void cube(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;for(int k=q;k<=q+du;k++)t=Math.max(t,skyline[k]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas full");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(String m,int s,float x,float y,float z,int w,int h,int d){
            cube(m,s>0?x:-x-w,y,z,w,h,d);
        }
        void finish(String id,String parent,float x,float y,float z,int side,int set,String kind){
            parts.add(new Section(id,parent,x,y,z,side,set,kind,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.cube("mantle",-5.62f,-2.82f,-7.44f,11,6,13);
        a.cube("belly",-4.68f,.84f,-7.23f,9,4,12);
        a.cube("dorsum",-5.18f,-3.77f,-6.50f,10,3,10);
        a.cube("dorsum",-3.83f,-4.25f,-7.10f,8,2,8);
        a.cube("patch",-2.13f,-4.49f,-1.49f,4,2,4);
        a.cube("collar",-4.57f,-3.06f,-9.05f,9,5,3);
        a.cube("collar",-4.07f,-2.46f,-10.12f,8,4,2);
        a.cube("mantle",-4.85f,-2.70f,4.59f,10,5,3);
        a.cube("mantle",-3.89f,-1.95f,6.82f,8,4,2);
        a.cube("tail",-2.70f,-1.29f,8.15f,5,3,1);
        a.cube("socket",-1.12f,-.50f,8.88f,2,2,1);
        for(int s:new int[]{-1,1}){
            a.side("mantle",s,4.75f,-2.29f,-5.98f,2,4,9);
            a.side("edge",s,4.61f,-3.02f,-5.62f,2,2,4);
            a.side("edge",s,4.73f,-3.21f,-1.20f,2,2,4);
            a.side("edge",s,3.86f,-2.88f,3.01f,2,2,3);
            a.side("crease",s,5.54f,.34f,-4.95f,1,2,7);
        }
        a.finish("carapace","",0,-5.74f,0,0,0,"torso");

        // Reconstruct the legacy allocation order exactly: only the original texture
        // regions are reserved here. No old eight-leg or paired dorsal-eye parts survive.
        var legacy=new ArrayList<Section>();
        for(int s:new int[]{-1,1}){
            String suffix=s>0?"_p":"_n";
            a.cube("eyebed",-1.83f,-.54f,-1.25f,4,2,3);
            a.cube("compound",-1.54f,-1.52f,-1.39f,3,2,3);
            a.cube("compound",-1.27f,-1.83f,-.84f,2,1,2);
            a.cube("irisedge",-1.33f,-.76f,-1.68f,3,1,2);
            a.finish("eyeUV"+suffix,"carapace",0,0,0,s,0,"reuse");
            legacy.add(a.parts.removeLast());

            a.side("jawbase",s,-.46f,-.70f,-1.55f,2,2,2);
            a.side("jaw",s,-.36f,-.61f,-3.02f,1,2,2);
            a.side("jaw",s,-.89f,-.43f,-3.59f,1,1,2);
            a.side("jawtip",s,-1.27f,-.33f,-3.83f,1,1,1);
            a.finish("mandible"+suffix,"carapace",s*2.14f,.40f,-8.95f,s,0,"jaw");

            for(int k=0;k<4;k++){
                a.cube("socket",-1.08f,-.42f,-.98f,2,2,2);
                a.cube("upper",-1.00f,.80f,-.91f,2,3,2);
                a.cube("ridgetop",-.72f,2.69f,-.75f,1,2,2);
                a.cube("joint",-.79f,3.90f,-.79f,2,2,2);
                a.finish("upper"+k+suffix,"",0,0,0,s,k,"upper");
                legacy.add(a.parts.removeLast());
                a.cube("joint",-.78f,-.31f,-.87f,2,2,2);
                a.cube("lower",-.64f,.86f,-.67f,1,3,2);
                a.cube("lower",-.56f,3.31f,-.53f,1,2,1);
                a.finish("lower"+k+suffix,"",0,0,0,s,k,"lower");
                legacy.add(a.parts.removeLast());
                a.cube("talus",-.52f,-.43f,-.66f,1,2,1);
                a.cube("hook",-.48f,1.21f,-.47f,1,2,1);
                a.finish("claw"+k+suffix,"",0,0,0,s,k,"claw");
                legacy.add(a.parts.removeLast());
            }
        }
        for(int k=0;k<4;k++){
            a.cube("band",-.5f,-.08f,-.5f,1,3,1);
            a.finish("band"+k,"",0,0,0,0,k,"band");
        }
        var maps=new java.util.HashMap<String,List<Box>>();
        for(var k:legacy) maps.put(k.id(),k.boxes());

        var base=maps.get("eyeUV_n");
        var wing=maps.get("eyeUV_p");
        // This is one low, continuous voxel hemisphere with a matte painted cover cue,
        // not two spheres, not alpha/transmission, and not an emitting texture.
        a.parts.add(new Section("dorsal_compound","carapace",0,-4.22f,-4.77f,0,0,"dome_root",List.of()));
        // Three closed nested tiers, each octagonal in silhouette with a local facet
        // glint. Existing painted eye UVs supply all cues; there is no blended layer.
        eyeTier(a,"crown_base",base.get(0),"eye_rim",-0.06f,4.25f,.58f,4.45f);
        eyeTier(a,"crown_mid",base.get(1),"eye_facet",-.60f,3.80f,.65f,3.96f);
        eyeTier(a,"crown_high",wing.get(1),"eye_facet",-1.20f,3.06f,.66f,3.30f);
        eyeTier(a,"crown_glint",wing.get(2),"eye_cap_hint",-1.81f,1.90f,.42f,2.29f);
        for(int s:new int[]{-1,1}){
            String suf=s>0?"_p":"_n";
            var uv=maps.get("eyeUV_n"); // Dark lateral-only patch, disjoint from the dorsal facet UVs.
            a.parts.add(new Section("lateral_eye"+suf,"carapace",s*4.58f,-1.82f,-8.55f,s,0,"lateral",
                    List.of(at(uv.get(2),"eye_black",-.98f,-.50f,-1.01f))));
            for(int k=0;k<LEG_PAIRS;k++)for(String type:new String[]{"upper","lower","claw"}){
                var sample=maps.get(type+(k%4)+suf);
                a.parts.add(new Section(type+k+suf,"",0,0,0,s,k,type,sample));
            }
        }
        return List.copyOf(a.parts);
    }
    private static void eyeTier(Atlas a,String id,Box tex,String material,float y,float x,float h,float z){
        float wa=x*.705f, wb=(x-wa)/2f;
        eyeTile(a,id+"_centre",tex,material,0,y,0,wa,h,z);
        for(int sign:new int[]{-1,1}) {
            eyeTile(a,id+(sign<0?"_n":"_p"),tex,material,sign*(wa+wb)*.50f,y,0,wb,h,z*.72f);
        }
    }
    private static void eyeTile(Atlas a,String name,Box tex,String material,float x,float y,float z,float w,float h,float d){
        a.parts.add(new Section(name,"dorsal_compound",x,y,z,0,0,"dome_tile",List.of(
             at(tex,material,-tex.w()*.5f,-tex.h(),-tex.d()*.5f)
        ),w/tex.w(),h/tex.h(),d/tex.d()));
    }
    private static Box at(Box t,String material,float x,float y,float z){
        return new Box(material,t.u(),t.v(),x,y,z,t.w(),t.h(),t.d());
    }
    public static final List<Section> SECTIONS=build();
    public static final double UPPER_NOMINAL=5, LOWER_NOMINAL=5, TIP_NOMINAL=3.30;
    private static double blend(double a,double b,double t){return a+(b-a)*t;}

    private static float clip(float g){return Float.isFinite(g)?Math.clamp(g,0f,1f):0;}
    private static double smoothing(float t){double v=clip(t);return v*v*(3-2*v);}
    public static V body(float reel) {
        double t=smoothing(reel);
        return new V(-.94+1.82*t,-5.82+.53*t,1.47-2.05*t);
    }
    public static Leg leg(int s,int k,float age,float step,float reel){
        return leg(s,k,age,step,reel,WALK);
    }
    /** WALK/brace, TUCK and CURRENT are art poses, never attack, collision or AI. */
    public static Leg leg(int s,int k,float age,float step,float reel,int stance){
        if((s!=1&&s!=-1)||k<0||k>=LEG_PAIRS||stance<WALK||stance>CURRENT)
            throw new IllegalArgumentException("leg index or stance");
        V b=body(reel);
        double f=k/(double)(LEG_PAIRS-1), xArch=Math.sin(Math.PI*f);
        double t=Float.isFinite(age)?age%CYCLE:0;
        double u=t*2*Math.PI/CYCLE+((k+(s==1?2:0))%4)*Math.PI*.5;
        double swing=Math.max(0,Math.sin(u))*smoothing(step);
        double rise=stance==WALK?.87*swing:stance==TUCK?5.40:1.10+.56*Math.sin(u);
        double span=9.25+2.38*xArch;
        double tuck=stance==TUCK?1.0:stance==CURRENT?.62:0;
        double xdrift=stance==CURRENT?.21*Math.cos(u)*tuck:.13*swing;
        double zslide=(stance==WALK?.09*swing:.13)*Math.cos(u);
        double rx=4.67+.66*xArch;
        double rootz=-6.72+12.80*f;
        V root=b.add(new V(s*rx,.65,rootz));
        V tip=new V(s*(blend(span,rx+2.22,tuck)+xdrift),-.11-rise,
                    blend(-9.10+16.90*f,b.z()+rootz+1.21,tuck)+zslide);
        V ankle=tip.add(new V(-s*blend(.20,.43,tuck),-.62+.85*tuck,.06+.31*tuck));
        double kz=blend(root.z(),ankle.z(),.48);
        // Resolve fixed lengths in local XY after accounting for each bone's Z.
        // Keeps all 24 independent pairs ordered in their lanes through all phases.
        double L1=4.04+.42*xArch,L2=3.99+.43*xArch;
        double r1=Math.sqrt(L1*L1-Math.pow(kz-root.z(),2));
        double r2=Math.sqrt(L2*L2-Math.pow(ankle.z()-kz,2));
        double dx=s*(ankle.x()-root.x()),dy=ankle.y()-root.y();
        double dist=Math.hypot(dx,dy);
        if(!(dist>Math.abs(r1-r2)&&dist<r1+r2))throw new IllegalStateException("art posture beyond leg reach");
        double q=(r1*r1-r2*r2+dist*dist)/(2*dist);
        double lift=Math.sqrt(r1*r1-q*q);
        V knee=new V(root.x()+s*(dx*q+dy*lift)/dist,root.y()+(dy*q-dx*lift)/dist,kz);
        return new Leg(root,knee,ankle,tip,stance==WALK&&swing<1e-5);
    }

    /** Illustration only: the distal end is a fixed mark, not a target/physics/attachment handler. */
    public static V[] strap(float reel){
        double t=smoothing(reel);
        V b=body(reel);
        return new V[]{
            b.add(TAIL_SOCKET),
            b.add(new V(3.56,.79,9.25-.62*t)),
            new V(7.26+.51*t,-3.70+.26*t,7.38-2.08*t),
            new V(12.25+.27*t,-2.30+.24*t,2.84-1.70*t),
            ROCK_MARK
        };
    }
    private static Pose bone(V a,V b,double nominal,float thick,boolean visible){
        V d=b.sub(a);
        float pitch=(float)Math.atan2(d.z(),Math.hypot(d.x(),d.y()));
        float roll=(float)Math.atan2(-d.x(),d.y());
        return new Pose((float)a.x(),(float)a.y(),(float)a.z(),pitch,0,roll,thick,(float)(d.len()/nominal),thick,visible);
    }
    public static Pose pose(Section s,float age,float walk,float reel,boolean tether){
        return pose(s,age,walk,reel,tether,WALK);
    }
    public static Pose pose(Section s,float age,float walk,float reel,boolean tether,int stance){
        switch(s.type()){
            case "torso" -> { V p=body(reel);return new Pose((float)p.x(),(float)p.y(),(float)p.z(),0,0,0,1,1,1,true); }
            case "upper","lower","claw" -> {
                Leg f=leg(s.side(),s.set(),age,walk,reel,stance);
                float gauge=(float)(.089+.047*Math.sin(Math.PI*s.set()/(LEG_PAIRS-1.0)));
                return switch(s.type()){
                    case "upper" -> bone(f.root(),f.knee(),UPPER_NOMINAL,gauge,true);
                    case "lower" -> bone(f.knee(),f.ankle(),LOWER_NOMINAL,gauge*.85f,true);
                    default -> bone(f.ankle(),f.tip(),TIP_NOMINAL,gauge*.69f,true);
                };
            }
            case "band" -> {
                V[] rope=strap(reel);
                return bone(rope[s.set()],rope[s.set()+1],2.92f,s.set()==0?.62f:-.033f*s.set()+.61f,tether);
            }
            case "lateral" -> {return new Pose(s.x(),s.y(),s.z(),0,0,0,.78f,.83f,.78f,true);}
            case "dome_tile" -> {return new Pose(s.x(),s.y(),s.z(),0,0,0,s.sx(),s.sy(),s.sz(),true);}
            default -> { return new Pose(s.x(),s.y(),s.z(),0,s.type().equals("jaw")?s.side()*.04f:0,0,1,1,1,true); }
        }
    }
}
