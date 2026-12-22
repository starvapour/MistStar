package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Pure local visual geometry. Coordinates use -Y up, -Z forward. No movement or interaction logic. */
public final class CavernMantisCrabGeometry {
    public static final int ATLAS=256;
    public static final float FLOOR=43.25f, CENTER=5.75f;
    public static final float AXIAL_PIXELS=59f, NOMINAL_METRES=10f, SCALE=(NOMINAL_METRES-.1f)*16f/AXIAL_PIXELS;
    private CavernMantisCrabGeometry() {}
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,int side,int pair,int kind,float x,float y,float z,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,
                       boolean visible,float sx,float sy,float sz) {}
    public record Point(float x,float y,float z) {
        Point minus(Point a) {return new Point(x-a.x,y-a.y,z-a.z);}
        public float length(){return (float)Math.sqrt(x*x+y*y+z*z);}
    }
    public record Grip(Point root,Point knee,Point toe,boolean planted) {}
    public static final List<Section> SECTIONS=make();
    private static final class Build {
        int u=0,v=0,row=0;
        final List<Section> sections=new ArrayList<>();
        Box box(String mat,float x,float y,float z,int w,int h,int d) {
            int width=2*(w+d)+2, height=h+d+2;
            if (u+width>ATLAS) {v+=row; u=0; row=0;}
            if (v+height>ATLAS) throw new IllegalStateException("atlas overflow "+mat);
            var b=new Box(mat,u,v,x,y,z,w,h,d);
            u+=width; row=Math.max(row,height); return b;
        }
        void part(String id,String parent,int side,int pair,int type,float x,float y,float z,Box... box) {
            sections.add(new Section(id,parent,side,pair,type,x,y,z,List.of(box)));
        }
    }
    private static List<Section> make() {
        var a=new Build();
        a.part("axis","",0,0,1,0,0,0,
              a.box("belly",-9,-2,-21,18,8,25),
              a.box("throat",-7,-2,-27,14,6,9),
              a.box("chin",-6,3,-25,12,3,10),
              a.box("crown",-10,-8,-23,20,7,15),
              a.box("crest",-6,-10,-22,12,4,11),
              a.box("saddle",-12,-8,-10,24,9,15),
              a.box("crest",-7.5f,-11.6f,-7.7f,15,3,8),
              a.box("crown",-9,-10.5f,-11,18,5,14),
              a.box("brow",-6,-5,-27,12,4,8),
              a.box("sternum",-8,1,2,16,5,10));
        for (int s:new int[]{-1,1}) {
            String p=s<0?"l":"r";
            a.part("cheek_"+p,"axis",s,0,0,s*10,-3,-17,
                 a.box("cheek",-3,-3,-7,6,7,20),
                 a.box("skirt",-2,-2,-4,4,5,21),
                 a.box("shoulder",-3,1,0,6,5,9));
        }
        String parent="axis";
        for (int i=0;i<4;i++) {
            int w=19-3*i,z=i==0?5:(i==3?7:6);
            var base=a.box("belly",-w/2f+1,-1,0,w-2,6,8);
            var outer=a.box("segment"+(i%2),-w/2f,-5,0,w,6,8);
            var crown=a.box("cap"+(i%2),-(w-4)/2f,-7.8f+i*.25f,.8f,w-4,4,7);
            var l=a.box("flange",-w/2f-1,-3,1,3,5,6);
            var r=a.box("flange",w/2f-2,-3,1,3,5,6);
            String id="abdomen_"+i;
            a.part(id,parent,0,i,2,0,i==0?0:0.3f,z,base,outer,crown,l,r);
            parent=id;
        }
        a.part("tail",parent,0,5,2,0,.1f,3,
               a.box("shield",-5,-4,0,10,4,3),a.box("flange",-3,-2,2,6,4,3));
        for (int s:new int[]{-1,1}) {
            String p=s<0?"l":"r";
            a.part("peduncle_"+p,"axis",s,0,3,s*6.1f,-4.1f,-23.2f,
                   a.box("socket",-2,-3,-3,4,5,4),a.box("peduncle",-1.5f,-6,-6,3,6,4));
            a.part("eye_"+p,"peduncle_"+p,s,0,4,s*.2f,-5.7f,-5.1f,
                   a.box("eye_rim",-2.5f,-2.5f,-2.5f,5,5,5),
                   a.box("eye",-2,-1.9f,-3.15f,4,4,2),
                   a.box("eye",-1.5f,-3,-2,3,2,4));
            String prev="axis";
            for (int n=0;n<5;n++) {
                final int len=new int[]{9,10,9,9,6}[n];
                String name="antenna_"+p+"_"+n;
                float width=n<2?2:1;
                a.part(name,prev,s,n,5,n==0?s*4.2f:0,n==0?-1.5f:0,n==0?-26f:-new int[]{9,10,9,9,6}[n-1]+.35f,
                       a.box(n%2==0?"antenna":"antenna_deep",-width/2,-width/2,-len,(int)width,(int)width,len));
                prev=name;
            }
        }
        for (int s:new int[]{-1,1}) for (int i=0;i<3;i++) {
            String k=(s<0?"l":"r")+"_"+i; int w=5-i, fore=i==0?4:3;
            a.part("limb_"+k,"",s,i,6,0,0,0,
                   a.box("limb_root",-w*.5f,-.8f,-2,w,5,4),
                   a.box("limb_upper",-w*.5f+.4f,3,-1.7f,w-1,8,3));
            if(i==0) {
                a.part("knee_"+k,"",s,i,7,0,0,0,
                       a.box("joint",-2.5f,-1,-2,5,5,4),
                       a.box("mantis_plate",-3.1f,2,-2.7f,6,5,5),
                       a.box("mantis_rib",s*.85f-1.5f,2.5f,-3.2f,3,4,2),
                       a.box("mantis_plate",-2.25f,6,-2.0f,4,4,4),
                       a.box("limb_lower",-1.4f,8,-1.7f,3,3,3));
            } else {
                a.part("knee_"+k,"",s,i,7,0,0,0,
                       a.box("joint",-w*.5f,-1,-2,w,4,4),
                       a.box("limb_lower",-fore*.5f,2,-1.8f,fore,8,4));
            }
            a.part("toe_"+k,"",s,i,8,0,0,0,
                   a.box("tip",-1.5f,-2.9f,-3.2f,3,2,5),a.box("toe",-1,-1f,-4.4f,2,1,6));
        }
        // Reuse the bone tips and carapace colours without disturbing the original UV layout.
        var tooth=a.sections.stream().flatMap(v->v.boxes.stream()).filter(v->v.material.equals("toe")).findFirst().orElseThrow();
        var dark=a.sections.stream().flatMap(v->v.boxes.stream()).filter(v->v.material.equals("antenna_deep")).findFirst().orElseThrow();
        for(int side:new int[]{-1,1}) {
            String id=side<0?"l":"r";
            for(int j=0;j<4;j++) a.part("tooth_"+id+j,"axis",side,j,0,side*(.7f+j*1.4f),3.7f,-26.8f,
                new Box("tooth",tooth.u,tooth.v,-.5f,0,-1.3f,1,1,2));
            for(int i=0;i<3;i++) {
                String key=id+"_"+i;
                a.part("edge_"+key,"knee_"+key,side,i,0,0,0,0,
                    new Box("bone_edge",tooth.u,tooth.v,-.8f,6.6f,-2.55f,2,1,2),
                    new Box("bone_edge",tooth.u,tooth.v,-.75f,7.55f,-2.8f,2,1,2),
                    new Box("bone_edge",tooth.u,tooth.v,-.5f,8.45f,-2.95f,1,1,2),
                    new Box("joint_tuft",dark.u,dark.v,-.6f,.27f,-3.2f,1,1,2),
                    new Box("joint_tuft",dark.u,dark.v,.6f,.55f,-3.5f,1,1,2));
            }
        }
        return List.copyOf(a.sections);
    }
    private static float clamp(float v) {return Float.isFinite(v)?Math.max(0f,Math.min(1f,v)):0;}
    private static float periodic(float phase) {return Float.isFinite(phase)?phase-(float)Math.floor(phase):0;}
    private static float sin(float angle){return (float)Math.sin(angle);}
    /** Contact art only; feet move through local keyframes. Nothing samples terrain. */
    public static Grip grip(int side,int pair,float phase,float climb,float slash) {
        if(Math.abs(side)!=1||pair<0||pair>=3) throw new IllegalArgumentException("limb");
        climb=clamp(climb);
        float t=periodic(phase+(side>0?.5f:0f)+pair*.19f);
        boolean planted=t<=.64f||climb==0;
        float passing=planted?0:sin((t-.64f)/.36f*(float)Math.PI);
        float reach=(pair==0?4.7f:3.2f)*passing*climb;
        Point root=new Point(side*new float[]{8.5f,10.5f,9.5f}[pair],new float[]{-.7f,1,1.5f}[pair],new float[]{-18,-4,8}[pair]);
        float swing=pair==0?clamp(slash):0;
        Point knee=new Point(side*(new float[]{20,23,20}[pair]-swing*3),
            new float[]{16,18,19}[pair]-reach*.32f-swing*7,
            new float[]{-23,-5,13}[pair]-reach*.6f-swing*4);
        Point toe=new Point(side*(new float[]{24,28,24}[pair]-swing*8),
            FLOOR-reach-swing*15,
            new float[]{-26,-6,18}[pair]+sin((t-.32f)*6.2831853f)*climb*2-reach*.65f-swing*11);
        return new Grip(root,knee,toe,planted);
    }
    private static Pose point(Point o,Point end,float nominal) {
        Point d=end.minus(o);float length=d.length();
        float pitch=(float)Math.asin(d.z/length), roll=(float)Math.atan2(-d.x,d.y);
        return new Pose(o.x,o.y,o.z,pitch,0,roll,true,1,length/nominal,1);
    }
    public static Pose pose(Section s,float phase,float climb,float slash) {
        climb=clamp(climb);
        float t=periodic(phase)*6.283185307f;
        float x=s.x,y=s.y,z=s.z,pitch=0,yaw=0,roll=0;
        switch(s.kind) {
            case 1 -> {pitch=.007f*climb*sin(t); y-=climb*.1f;}
            case 2 -> {pitch=.025f+climb*.018f*sin(t-s.pair*.69f); yaw=.024f*climb*sin(t-s.pair*.62f);}
            case 3 -> {pitch=-.13f-.11f*climb+.095f*sin(t+s.side*.75f); yaw=s.side*-.11f;}
            case 4 -> {pitch=.025f*climb; yaw=-s.side*.08f;}
            case 5 -> {
                pitch=new float[]{-.11f,.09f,.08f,.27f,.34f}[s.pair]+.082f*climb*sin(t+.61f*s.pair+s.side);
                yaw=-s.side*new float[]{.39f,.17f,.15f,-.08f,-.11f}[s.pair]+.077f*sin(t-.8f*s.pair+s.side);
            }
            case 6,7,8 -> {
                Grip g=grip(s.side,s.pair,phase,climb,slash);
                if(s.kind==6)return point(g.root,g.knee,10.5f);
                if(s.kind==7)return point(g.knee,new Point(g.toe.x,g.toe.y-1.8f,g.toe.z),s.pair==0?11f:10f);
                Point q=g.toe; x=q.x; y=q.y; z=q.z;
                yaw=-s.side*(s.pair==2?.39f:.2f);
                if(!g.planted) pitch=.12f*climb;
            }
        }
        return new Pose(x,y,z,pitch,yaw,roll,true,1,1,1);
    }
}
