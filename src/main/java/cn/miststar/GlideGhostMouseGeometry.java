package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Dark-grey climbing rodent, model forward -Z and +Y down. World behaviors are deliberately absent. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class GlideGhostMouseGeometry {
    private GlideGhostMouseGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="glide_ghost_mouse";
    public static final float SCALE=.35f;
    public static final int CYCLE=28;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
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
    public static final int GRID_U=5, GRID_V=7;
    public static final int MEMBRANE_U0=133,MEMBRANE_U1=182,MEMBRANE_V=204,MEMBRANE_WIDTH=33,MEMBRANE_HEIGHT=37;
    public record Vertex(double x,double y,double z,float u,float v) {}
    public record Quad(Vertex a,Vertex b,Vertex c,Vertex d,int side) {}
    private static List<Section> build(){
        var a=new Builder();
        a.box("back",-3.93f,-4.27f,-6.46f,8,8,14);
        a.box("back",-3.3f,-5.06f,-4.42f,7,4,11);
        a.box("flank",-4.18f,-2.44f,-4.73f,8,6,12);
        a.box("belly",-3.22f,2.85f,-4.94f,6,3,11);
        a.box("belly",-2.59f,3.61f,-3.9f,5,2,8);
        a.box("rump",-3.56f,-2.81f,5.41f,7,6,6);
        a.box("shoulder",-3.45f,-2.99f,-7.92f,7,6,5);
        a.finish("body","",0,0,0,0);
        a.box("head",-3.36f,-3.22f,-3.89f,7,6,7);
        a.box("head",-2.68f,-3.86f,-3.01f,5,3,5);
        a.box("cheek",-3.10f,-1.81f,-4.97f,6,5,6);
        a.box("muzzle",-2.48f,-.94f,-6.24f,5,3,3);
        a.box("muzzle",-1.63f,-.66f,-7.38f,3,2,2);
        a.box("nose",-1.0f,-.42f,-7.8f,2,1,1);
        a.box("belly",-2.22f,1.52f,-6.38f,4,2,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_rim",2.85f,-2.1f,-4.48f,1,2,3);
            a.pair(s,"eye",3.37f,-1.58f,-4.49f,1,1,2);
        }
        a.finish("head","body",0,-1.22f,-6.62f,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            a.box("ear",-1.61f,-2.14f,-.49f,3,3,2);
            a.box("ear",-1.13f,-2.68f,-.51f,2,2,2);
            a.box("ear_inner",-1.14f,-2.06f,-1.02f,2,2,1);
            a.finish("ear_"+tag,"head",s*2.68f,-2.46f,1.49f,s);
            for(boolean fore:new boolean[]{true,false}){
                String id=(fore?"fore_":"hind_")+tag;
                a.pair(s,"limb",-.89f,-1.32f,-1.41f,fore?4:5,3,3);
                a.pair(s,"limb",fore?2.12f:2.88f,-.77f,-.92f,3,2,2);
                a.finish(id,"body",s*(fore?3.45f:3.47f),fore?1.51f:1.72f,fore?-5.03f:5.39f,s);
                a.pair(s,"soft_limb",-.63f,-.82f,-.83f,4,2,2);
                a.pair(s,"paw",2.52f,-.59f,-1.06f,3,1,3);
                a.pair(s,"toe",4.49f,-.56f,-.72f,1,1,2);
                a.finish(id+"_paw",id,s*(fore?4.40f:4.91f),.13f,.07f,s);
            }
        }
        a.box("tail",-1.01f,-1.19f,-.75f,2,2,5);
        a.finish("tail_0","body",0,-.62f,9.54f,0);
        a.box("tail",-.71f,-.52f,-.77f,1,1,5);
        a.finish("tail_1","tail_0",.12f,.05f,3.88f,0);
        a.box("tail_tip",-.52f,-.44f,-.67f,1,1,5);
        a.finish("tail_2","tail_1",.04f,-.03f,3.98f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    public record Modes(float wall,float glide,float water) {}
    public static Modes modes(float glide,float swim){
        float v=unit(swim), g=unit(glide)*(1-v);
        return new Modes(Math.max(0,1-g-v),g,v);
    }
    private static float sin(float a){return (float)Math.sin(a);}
    private static float cos(float a){return (float)Math.cos(a);}
    /** Visual poses for folded clinging, descent gliding, or water paddles. No control or locomotion. */
    public static Pose pose(Section s,float age,float glide,float swim){
        var mode=modes(glide,swim); float w=mode.wall,g=mode.glide,a=mode.water;
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0, k=s.side;
        switch(s.id){
          case "body" -> {p=-1.510f*w+.16f*g+.067f*a*sin(t);j=.073f*a*sin(t);r=.056f*g*cos(t)+.061f*a*sin(t*.5f);}
          case "head" -> {p=.18f*w-.15f*g-.089f*a*sin(t);j=.062f*w*sin(t*.5f);}
          case "ear_n","ear_p" -> {p=.25f*w+.44f*g+.39f*a;j=k*.16f;r=k*(.23f+.09f*w);}
          case "tail_0" -> {p=.35f*w-.15f*g+.12f*a*sin(t-.45f);j=.15f+.17f*a*sin(t-.67f);}
          case "tail_1","tail_2" -> {p=.13f*w+.065f*a*cos(t-.45f);j=-.14f+.22f*a*sin(t-.86f);}
          default -> {
            boolean fore=s.id.startsWith("fore_"),paw=s.id.endsWith("_paw");
            float cyc=sin(t+(k>0?0:(float)Math.PI)+(fore?0:1.11f));
            if(paw){
              j=k*(w*(fore?1.433f:-1.178f)+g*(fore?.09f:-.08f)+a*(fore?-.69f:.73f));
              r=k*(w*(fore?-.375f:-1.136f)+g*.13f+a*(.65f+.25f*cyc));
              p=w*(fore?.959f:-.177f)+a*(.23f*cyc+.30f)*(fore?1:-1);
            }else{
              j=k*(w*(fore?.057f:.001f)+g*(fore?.93f:-.62f)+a*((fore?.52f:-.80f)+.22f*cyc));
              r=k*(w*(fore?1.340f:1.332f)+g*.11f+a*(.66f+.21f*cyc));
              p=w*(fore?.035f:-.321f)+a*.19f*cyc;
            }
          }
        }
        return new Pose(x,y,z,p,j,r,true);
    }
    public static double[] matrix(Pose p){
        double c=Math.cos(p.pitch),a=Math.sin(p.pitch),d=Math.cos(p.yaw),b=Math.sin(p.yaw),f=Math.cos(p.roll),g=Math.sin(p.roll);
        return new double[]{f*d,f*b*a-g*c,f*b*c+g*a,p.x, g*d,g*b*a+f*c,g*b*c-f*a,p.y, -b,d*a,d*c,p.z};
    }
    public static double[] combine(double[] a,double[] b){
        double[] n=new double[12];
        for(int i=0;i<3;i++)for(int j=0;j<4;j++){
            int h=i*4;n[h+j]=a[h]*b[j]+a[h+1]*b[4+j]+a[h+2]*b[8+j]+(j==3?a[h+3]:0);
        }
        return n;
    }
    public static java.util.Map<String,double[]> frames(float age,float glide,float swim){
        var frames=new java.util.LinkedHashMap<String,double[]>();
        frames.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        for(var s:SECTIONS)frames.put(s.id,combine(frames.get(s.parent),matrix(pose(s,age,glide,swim))));
        return frames;
    }
    public static double[] apply(double[] m,double x,double y,double z){
        return new double[]{m[0]*x+m[1]*y+m[2]*z+m[3],m[4]*x+m[5]*y+m[6]*z+m[7],m[8]*x+m[9]*y+m[10]*z+m[11]};
    }
    /** Anatomical topology: sewn at the torso and each existing paw. Morphs in place, uses no detached fins. */
    public static List<Quad> membranes(float age,float glide,float swim){
        var modes=modes(glide,swim);
        var t=frames(age,glide,swim);
        var patch=new ArrayList<Quad>();
        for(int side:new int[]{-1,1}){
            String tag=side<0?"n":"p";
            double[] body=t.get("body");
            var a=apply(t.get("fore_"+tag+"_paw"),side*3.45,.15,.22);
            var b=apply(t.get("hind_"+tag+"_paw"),side*3.45,.15,.22);
            var in=apply(body,0,1,0); // body-local ventral normal is in[xyz] minus its translation
            in[0]-=body[3];in[1]-=body[7];in[2]-=body[11];
            Vertex[][] grid=new Vertex[GRID_U+1][GRID_V+1];
            double base=side<0?MEMBRANE_U0:MEMBRANE_U1;
            for(int v=0;v<=GRID_V;v++){
              double q=(double)v/GRID_V,sag=Math.sin(q*Math.PI);
              var root=apply(body,side*(3.27+.20*sag),1.98-.26*sag,-5.30+10.88*q);
              double scallop=(.32*modes.wall+.16*modes.glide+.47*modes.water)*sag;
              double[] edge=new double[3];
              for(int k=0;k<3;k++)edge[k]=(1-scallop)*(a[k]*(1-q)+b[k]*q)+scallop*root[k];
              for(int u=0;u<=GRID_U;u++){
                double m=(double)u/GRID_U;
                double ridge=sag*Math.sin(Math.PI*m)*(.68+.39*Math.cos(q*3*Math.PI))
                    *(.83*modes.wall-.41*modes.glide+.80*modes.water);
                grid[u][v]=new Vertex(root[0]*(1-m)+edge[0]*m+in[0]*ridge,
                    root[1]*(1-m)+edge[1]*m+in[1]*ridge,root[2]*(1-m)+edge[2]*m+in[2]*ridge,
                    (float)(base+.5+m*(MEMBRANE_WIDTH-1))/ATLAS,(float)(MEMBRANE_V+.5+q*(MEMBRANE_HEIGHT-1))/ATLAS);
              }
            }
            for(int u=0;u<GRID_U;u++)for(int v=0;v<GRID_V;v++){
                var p=grid[u][v];var q=grid[u+1][v];var r=grid[u+1][v+1];var s=grid[u][v+1];
                patch.add(side>0?new Quad(p,q,r,s,side):new Quad(p,s,r,q,side));
            }
        }
        return List.copyOf(patch);
    }
}
