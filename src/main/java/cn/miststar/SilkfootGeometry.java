package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Minute ceiling-dwelling filament insect, forward -Z, +Y down, ceiling Y=0 in the pose only. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SilkfootGeometry {
    private SilkfootGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="silkfoot";
    // Mouth to abdomen, without antennae or the retracting strand.
    public static final float SCALE=16*.133f/26.10f;
    public static final int CYCLE=52;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible,float sx,float sy,float sz) {}
    private static final class Builder {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String material,float x,float y,float z,int w,int h,int d) {
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;
                for(int j=q;j<=q+du;j++) t=Math.max(t,sky[j]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int k=u;k<=u+du;k++) sky[k]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            parts.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        void pair(int side,String m,float inner,float y,float z,int w,int h,int d){
            box(m,side<0?-inner-w:inner,y,z,w,h,d);
        }
    }
    public record Node(double x,double y,double z) {}
    private static final float[] LEGS_Z={-2.13f,.58f,3.18f};
    private static final double[] OUT={7.67,8.3,7.04};
    private static final double[] FOR={-5.65,.67,6.45};
    private static final double[] BOX_LENGTH={5,5,4};
    private static List<Section> build(){
        var a=new Builder();
        a.box("core",-1.65f,-1.55f,-4.17f,3,3,9);
        a.box("core_top",-1.19f,-2.03f,-3.27f,2,2,6);
        a.box("joint_band",-1.01f,-1.19f,3.79f,2,2,5);
        a.box("abdomen",-1.48f,-1.66f,5.26f,3,3,7);
        a.box("abdomen",-1.16f,-1.88f,6.28f,2,2,6);
        a.box("abdomen",-1.01f,-1.28f,10.74f,2,2,5);
        a.box("body_tip",-.66f,-.88f,13.86f,1,1,4);
        a.box("body_tip",-.44f,-.48f,16.39f,1,1,2);
        // Reuse the narrow tip tile on the raised ridge, preserving the glow mask UVs.
        var tip=a.boxes.getLast();
        a.boxes.add(new Box("ridge",tip.u,tip.v,-.56f,-1.52f,13.63f,1,1,2));
        a.finish("body","",0,10.0f,0,0);
        a.box("head",-1.14f,-1.45f,-2.47f,2,3,4);
        a.box("head",-1.52f,-.86f,-2.18f,3,2,3);
        a.box("mouth",-1.03f,.26f,-3.81f,2,2,3);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",.94f,-.97f,-1.82f,1,1,2);
            a.pair(s,"eye",1.42f,-.74f,-1.93f,1,1,1);
        }
        a.finish("head","body",0,-.22f,-3.90f,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            a.box("filament",-.45f,-.44f,-.41f,1,1,5);
            a.finish("antenna_"+tag,"head",s*.89f,-1.12f,-1.53f,s);
            a.box("filament",-.46f,-.49f,-.37f,1,1,4);
            a.finish("antenna_"+tag+"_curve","antenna_"+tag,0,.01f,4.0f,s);
            a.box("filament",-.46f,-.49f,-.25f,1,1,3);
            a.finish("antenna_"+tag+"_tip","antenna_"+tag+"_curve",0,0,3.3f,s);
            for(int i=0;i<3;i++)for(int k=0;k<3;k++){
                String id="leg_"+tag+i+"_"+k;
                int len=(int)BOX_LENGTH[k];
                a.box("shaft",-.47f,-.46f,k==2?-.17f:-.35f,1,1,k==2?len:len+1);
                if(k==2)a.box("grip_tip",-.44f,-.47f,3.20f,1,1,1);
                a.box("joint",-.53f,-.53f,-.19f,1,1,1);
                // Fine visible fibers, rooted on each of the three leg sections.
                for(int m=0;m<(k==2?2:3);m++){
                    int side=(m%2==0?s:-s);
                    a.pair(side,"fiber",.09f,-.49f,.95f+m*1.10f,1,1,1);
                }
                a.finish(id,"body",0,0,0,s);
            }
        }
        a.box("oral_link",-.45f,-.12f,-.44f,1,7,1);
        for(int j=0;j<5;j++){
            float d=.87f+j*1.28f,offset=(j%2==1?.16f:0);
            a.box("bead",-.58f+offset,d,-.55f,1,1,1);
            if(j<4)a.box("bead_core",-.47f+offset,d-.17f,-.46f,1,1,1);
        }
        a.finish("oral_strand","head",0,1.03f,-2.94f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    public static double[] inset(String m){
        return switch(m){
            case "ridge"->new double[]{.08,.11,.04};
            case "shaft"->new double[]{.239,.231,0};case "joint"->new double[]{.15,.15,0};
            case "filament"->new double[]{.31,.31,0};case "fiber"->new double[]{.12,.35,.27};
            case "grip_tip"->new double[]{.28,.29,.15};case "oral_link"->new double[]{.314,0,.316};case "bead"->new double[]{.062,.04,.055};
            case "bead_core"->new double[]{.116,.18,.12};default->new double[]{0,0,0};
        };
    }
    private static float unit(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    private static double t(float age){return Float.isFinite(age)?age*2*Math.PI/CYCLE:0;}
    public static Node body(float age){
        double v=t(age);
        return new Node(.37*Math.sin(v),10.0+.20*Math.cos(v*.5),.29*Math.cos(v));
    }
    public static Node anchor(int side,int i){return new Node(side*OUT[i],0,FOR[i]);}
    public static Node[] chain(int side,int i,float age){
        var b=body(age);var end=anchor(side,i);double u=t(age);
        double s=i-1;
        return new Node[]{
            new Node(b.x+side*(1.06+.12*i),b.y-.62,b.z+LEGS_Z[i]),
            new Node(side*(3.71+.19*s)+.125*Math.sin(u+i),5.18+.17*Math.sin(u+.5*i),LEGS_Z[i]+s*.89+.15*b.z),
            new Node(end.x-side*(2.17+.32*(i%2)),1.79+.06*Math.cos(u+i),end.z-.79*s-.20),
            end
        };
    }
    public static Pose pose(Section s,float age,float extrude){
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0,sz=1,sy=1,sx=1;
        double a=t(age),f=unit(extrude);
        switch(s.id){
            case "body"->{var b=body(age);x=(float)b.x;y=(float)b.y;z=(float)b.z-2.45f;}
          case "head"->{p=(float)(.065+.032*Math.sin(a)); j=(float)(.048*Math.sin(a*.5));}
            case "antenna_n","antenna_p"->{j=(float)(Math.PI+s.side*.492);
              p=(float)(.30+.069*Math.sin(a+s.side*.4));r=s.side*.085f;}
          case "antenna_n_curve","antenna_p_curve"->{p=(float)(-.63+.12*Math.sin(a+s.side*.7));j=s.side*.24f;}
          case "antenna_n_tip","antenna_p_tip"->{p=-.49f;j=s.side*.22f;}
          case "oral_strand"->{p=(float)(-.065-.032*Math.sin(a));r=(float)(.054*Math.sin(a+.37));
              sy=(float)Math.max(.001,f*f*(3-2*f));}
          default->{
              int i=s.id.charAt(5)-'0', k=s.id.charAt(7)-'0';
              var path=chain(s.side,i,age);
              var from=path[k];var to=path[k+1];var b=body(age);
              double dx=to.x-from.x,dy=to.y-from.y,dz=to.z-from.z;
              double d=Math.sqrt(dx*dx+dy*dy+dz*dz);
              p=(float)-Math.asin(dy/d);j=(float)Math.atan2(dx,dz);
              x=(float)(from.x-b.x);y=(float)(from.y-b.y);z=(float)(from.z-b.z);sz=(float)(d/BOX_LENGTH[k]);
          }
        }
        return new Pose(x,y,z,p,j,r,!s.id.equals("oral_strand") || f>.015,sx,sy,sz);
    }
}
