package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Woolly body adapted to the six walking legs and two articulated foreblades of chapters 120–122. */
public final class WavebladeGeometry {
   private WavebladeGeometry(){}
   public static final int ATLAS=256;
   public static final float SCALE=1f;
   public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
   public record Section(String id,String parent,int side,int index,int kind,float x,float y,float z,List<Box> boxes){}
   public record Pose(float x,float y,float z,float pitch,float yaw,float roll,
        boolean visible,float sx,float sy,float sz){}
   public record Vec(float x,float y,float z){
      Vec sub(Vec a){return new Vec(x-a.x,y-a.y,z-a.z);}
      float len(){return (float)Math.sqrt(x*x+y*y+z*z);}
   }
   public record Step(Vec root,Vec knee,Vec foot,boolean planted){}
   public static final List<Section> SECTIONS=build();
   private static final class Build {
      int u,v,row;
      final List<Section> sections=new ArrayList<>();
      Box box(String m,float x,float y,float z,int w,int h,int d){
         int W=2*(w+d)+2,H=h+d+2;
         if(u+W>ATLAS){u=0;v+=row;row=0;}
         if(v+H>ATLAS)throw new IllegalStateException("atlas overrun at "+m);
         var b=new Box(m,u,v,x,y,z,w,h,d);u+=W;row=Math.max(row,H);return b;
      }
      void add(String id,String parent,int side,int k,int kind,float x,float y,float z,Box... b){
        sections.add(new Section(id,parent,side,k,kind,x,y,z,List.of(b)));
      }
   }
   private static List<Section> build() {
      var a=new Build();
      a.add("body","",0,0,1,0,0,0,
        a.box("underbody",-8,-12,-16,16,9,31),
        a.box("coat_mass",-9.75f,-17,-16,19,9,30),
        a.box("saddle",-7.75f,-20,-13.2f,16,7,24),
        a.box("nape",-6.65f,-16.2f,-20.5f,13,9,10),
        a.box("rump",-7.5f,-15.4f,12.7f,15,10,7));
      a.add("head","body",0,0,2,0,-10.81f,-18.3f,
        a.box("head",-5.78f,-4.7f,-5.8f,11,7,8),
        a.box("snout",-4.36f,-1.95f,-7.45f,8,4,5),
        a.box("chin",-3.45f,1.0f,-7.0f,7,2,6),
        a.box("brow",-4.7f,-4.7f,-6.75f,9,3,5));
      for(int s:new int[]{-1,1}){
        String h=s<0?"l":"r";
        a.add("eye_"+h,"head",s,0,3,s*3.95f,-1.67f,-5.68f,
          a.box("eye_lid",-1.45f,-1.34f,-1.09f,3,3,3),a.box("eye",-1.02f,-.74f,-1.53f,2,2,1));
        a.add("cheek_"+h,"head",s,0,0,s*4.7f,-.78f,-4.1f,
          a.box("ruff",-1.14f,-2.13f,-1.8f,2,5,4),a.box("ruff",s-1.07f,-1.67f,-.91f,2,4,2));
        String par="head";
        int[] length={6,6,5,5,3};
        for(int k=0;k<5;k++){
          String id="antenna_"+h+"_"+k;
          int w=k==0?2:1;
          a.add(id,par,s,k,4,k==0?s*2.98f:0,k==0?-3.65f:0,k==0?-5.97f:-length[k-1]+.30f,
            a.box(k%2==0?"antenna":"ant_shade",-w/2f,-w/2f,-length[k],w,w,length[k]));
          par=id;
        }
      }
      // Each patch is an independently rooted 3D layered volume, not a noise tile or thin only texture.
      for(int s:new int[]{-1,1})for(int k=0;k<7;k++){
         float z=-16.9f+k*5.31f+(k%2)*.33f+s*.18f;
         float x=s*(8.02f+(k==0||k==6?-.85f:.2f));
         float y=-13.40f+(k%3)*.92f;
         a.add("side_wool_"+s+"_"+k,"body",s,k,5,x,y,z,
               a.box("wool_side",-2.15f,-2.15f,-3.1f,5,7,5),
               a.box("wool_edge",s*2.5f-1.47f,-1.05f,-2.3f,3,7,4),
               a.box("wool_tip",s*3.54f-.83f,2.21f,-.92f,2,5+(k%2),2),
               a.box("strand",s*3.91f-.52f,1.16f,1.26f,1,7+(k%3),1),
               a.box("strand",s*3.24f-.45f,2.0f,-1.88f,1,7+((k+1)%3),1));
      }
      for(int s:new int[]{-1,0,1})for(int k=0;k<5;k++){
         float z=-13.70f+k*6.86f+(s==0?-1.22f:.43f*s);
         float x=s*(4.88f+.41f*(k%2))+(k%3)*.31f;
         float y=(s==0?-18.85f:-17.38f)-.55f*sin(k*.92f+s*1.47f);
         a.add("back_wool_"+s+"_"+k,"body",s,k,6,x,y,z,
               a.box("wool_back",-2.48f,-2.72f,-2.65f,5,5,5),
               a.box("wool_ridge",-1.85f,-4.10f-(k%3)*.32f,-1.87f,3+(k%2),4,3),
               a.box("wool_tip",-1.21f,-4.98f-(k%2)*.65f,-.70f,2,3,2));
      }
      for(int k=0;k<4;k++){
        a.add("nape_wool_"+k,"body",k<2?-1:1,k,7,-4.8f+k*3.2f,-16.7f,-18.4f+(k%2)*.85f,
               a.box("ruff",-1.85f,-2.71f,-1.4f,4,5,4),
               a.box("wool_ridge",-1.19f,-4.13f,-1.21f,3,4,2));
      }
      for(int s:new int[]{-1,1})for(int k=0;k<6;k++){
         String id=(s<0?"l":"r")+"_"+k;
         int w=(k==2||k==3)?4:3;
         a.add("leg_"+id,"",s,k,8,0,0,0,
               a.box("hip",-1.6f,-.57f,-1.36f,3,3,3),
               a.box("leg_thigh",-w/2f,1.25f,-1.43f,w,7,3),
               a.box("leg_wool",s*.60f-1.48f,1.87f,-1.61f,3,3,3));
         a.add("shin_"+id,"",s,k,9,0,0,0,
               a.box("joint",-1.60f,-.75f,-1.50f,3,4,3),
               a.box("shin",-1.28f,1.2f,-.87f,2,8,2));
         a.add("foot_"+id,"",s,k,10,0,0,0,
               a.box("tarsus",-1.0f,-1.29f,-2.1f,2,1,4),
               a.box("sole",-.75f,-1f,-2.45f,2,1,4));
      }
      // Retain the old atlas layout; remap the six supporting legs and the raised pair only.
      a.sections.removeIf(e->e.kind>=8 && (e.index==2 || e.index==4 || e.kind==10 && e.index==0));
      for(int s:new int[]{-1,1}) {
          String h=s<0?"l":"r";
          var eye=a.sections.stream().filter(e->e.id.equals("eye_"+h)).findFirst().orElseThrow().boxes.get(1);
          for(int i=0;i<2;i++) a.add("facet_"+h+i,"head",s,i,3,s*(4.42f+i*.5f),-2.62f+i*1.56f,-5.58f+.47f*i,
                  new Box("facet",eye.u,eye.v,-.53f,-.55f,-1.09f,1,1,1));
          var tip=a.sections.stream().filter(e->e.id.equals("antenna_"+h+"_2")).findFirst().orElseThrow().boxes.get(0);
          for(int i:new int[]{1,3,5}) {
              for(int j:new int[]{-1,1}) a.add("toe_"+h+i+"_"+j,"foot_"+h+"_"+i,s,j,11,.08f,-.5f,-1.3f,
                      new Box("toe",tip.u,tip.v,-.5f,-.5f,-3,1,1,3));
          }
          a.add("blade_"+h,"",s,0,12,0,0,0,
                  new Box("cuff",0,0,-1.5f,-.9f,-1.6f,3,2,3),
                  new Box("spine",0,6,-1.05f,.9f,-1,2,5,2),
                  new Box("blade",12,0,-.96f,1,-1.89f,2,5,1),
                  new Box("tip",18,0,-.48f,5.69f,-1.62f,1,2,1),
                  new Box("lip",24,0,-.39f,7.07f,-1.8f,1,1,1));
      }
      return List.copyOf(a.sections);

   }
   static float clamp(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
   static float period(float t){return Float.isFinite(t)?t-(float)Math.floor(t):0;}
   static float sin(float t){return (float)Math.sin(t);}
   public static Step step(int side,int pair,float phase,float gait){
       if(Math.abs(side)!=1||pair<0||pair>5)throw new IllegalArgumentException("leg");
       final float g=clamp(gait),t=period(phase+(side>0?.5f:0f)+.5f*((pair/2)%2));
       final boolean planted=g==0||t<=.64f;
       final float lift=planted?0:sin((t-.64f)/.36f*(float)Math.PI)*g;
       float z0=-12.65f+(pair/2)*13.55f;
       var root=new Vec(side*(7.92f+.38f*sin((pair+1)*.85f)),-8.25f+.51f*sin(pair*.8f),z0);
       var knee=new Vec(side*(12.15f+.52f*sin(pair*.8f)),-6.75f-lift*1.3f,
                        z0+(pair-2.5f)*.48f-.66f*lift);
       var foot=new Vec(side*(17.1f+.64f*sin(pair*.81f)),-2.29f*lift,
                        z0+(pair-2.55f)*1.00f-1.56f*lift);
       return new Step(root,knee,foot,planted);
   }
   private static Pose follow(Vec o,Vec q,float span){
       var d=q.sub(o);float l=d.len();
       float r=(float)Math.atan2(-d.x,d.y),p=(float)Math.asin(d.z/l);
       return new Pose(o.x,o.y,o.z,p,0,r,true,1,l/span,1);
   }
   public record Arm(Vec hinge,Vec elbow,Vec wrist,Vec tip) {}
   public static Arm arm(int side,float cross,float slash){
       float c=clamp(cross),s=Math.min(1-c,clamp(slash));
       var hinge=new Vec(side*7.58f,-9.2f,-14.1f);
       var elbow=new Vec(side*(13.2f-2.4f*c-1.4f*s),-7.2f-4.5f*c+2.4f*s,-20.75f-1.35f*s);
       var wrist=new Vec(side*(10.5f-7.84f*c-.9f*s),-9.8f-1.6f*c+4.2f*s,-27.1f-2.2f*s+side*.72f*c);
       var dir=new Vec(side*(-.27f-.56f*c+.01f*s),-.61f-.16f*c+1.07f*s,-.88f+.82f*c-.29f*s);
       float k=8f/dir.len();
       var tip=new Vec(wrist.x+k*dir.x,wrist.y+k*dir.y,wrist.z+k*dir.z);
       return new Arm(hinge,elbow,wrist,tip);
   }
   public static Pose pose(Section a,float phase,float gait,float cross,float slash){

       float g=clamp(gait);float t=period(phase)*6.2831853f;
       float x=a.x,y=a.y,z=a.z,p=0,r=0,w=0;
       switch(a.kind){
        case 1 -> {y-=.23f*g*sin(t*2);r=.032f*g*sin(t);}
        case 2 -> {w=.11f*g*sin(t+.28f);p=.09f*g*sin(t+.57f);}
        case 3 -> {w=-a.side*.105f;}
        case 4 -> {
           p=new float[]{-.13f,.12f,.07f,.03f,-.08f}[a.index]+.035f*sin(t-a.index*.74f+a.side*.34f);
           w=-a.side*new float[]{.28f,.13f,.05f,-.14f,.06f}[a.index]+.048f*g*sin(t-a.index*.48f+a.side);
        }
        case 5 -> {r=-a.side*(.17f+.055f*sin(a.index+.4f));w=.09f*sin(a.index*.42f+a.side);}
        case 6 -> {r=a.side*(.17f+.075f*sin(a.index+.2f));p=-.38f+.24f*sin(a.index*.67f+a.side*.8f);}
        case 7 -> {p=.39f+.06f*sin(a.index*.8f);r=a.side*.14f;}
        case 11 -> {w=a.index*.48f;}
        case 8,9,10,12 -> {
           if(a.index==0) {
               var b=arm(a.side,cross,slash);
               if(a.kind==8)return follow(b.hinge,b.elbow,7.61f);
               if(a.kind==9)return follow(b.elbow,b.wrist,8.70f);
               return follow(b.wrist,b.tip,8);
           }
           var q=step(a.side,a.index,phase,g);
           if(a.kind==8)return follow(q.root,q.knee,7.61f);
           if(a.kind==9)return follow(q.knee,new Vec(q.foot.x,q.foot.y-1.36f,q.foot.z),9.15f);
           x=q.foot.x;y=q.foot.y;z=q.foot.z;w=-a.side*(.14f+a.index*.043f);
           if(!q.planted)p=.04f*(-q.foot.y);
        }
       }
       return new Pose(x,y,z,p,w,r,true,1,1,1);
   }
}
