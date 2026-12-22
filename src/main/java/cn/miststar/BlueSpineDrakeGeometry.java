package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Gray-brown membrane-winged ancient drake; substrate Y=0, forward -Z, local Y down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class BlueSpineDrakeGeometry {
    private BlueSpineDrakeGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="blue_spine_drake";
    public static final float SCALE=.625f;
    public static final int CYCLE=28;
    public static final float MEMBRANE_INSET=.245f; // Pixel cutout atop a shallow membrane.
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
    private static List<Section> build(){
        var a=new Builder();
        a.box("pelt",-4.7f,-3.5f,-8,9,8,16);
        a.box("pelt",-3.9f,-5.15f,-5.8f,8,4,11);
        a.box("shoulder",-4.97f,-2.3f,-7.5f,10,5,7);
        a.box("belly",-3.4f,3.0f,-5.6f,7,3,10);
        a.box("belly",-2.8f,1.4f,4.2f,6,3,5);
        a.box("pelt",-2.55f,-2.1f,6.2f,5,5,5);
        a.finish("body","",0,-15f,0,0);
        a.box("neck",-2.45f,-2.55f,-5.5f,5,5,6);
        a.box("neck",-1.98f,-3.8f,-11.1f,4,5,7);
        a.box("neck",-1.45f,-4.1f,-14.05f,3,4,4);
        a.finish("neck","body",0,-1.5f,-6.1f,0);
        a.box("skull",-2.4f,-3.0f,-4,5,5,7);
        a.box("skull",-1.9f,-3.53f,-3.6f,4,2,5);
        a.box("jaw",-1.52f,.69f,-12.85f,3,1,11);
        a.box("beak",-1.9f,-1.58f,-10.98f,4,3,7);
        a.box("beak",-1.42f,-1.1f,-13.88f,3,2,4);
        a.box("tip",-.91f,-.48f,-16.01f,2,1,3);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",1.79f,-2.5f,-5.04f,1,3,4);
            a.pair(s,"eye",2.65f,-1.88f,-4.67f,1,1,2);
        }
        a.finish("head","neck",0,-2.55f,-12.6f,0);
        a.box("spine",-.92f,-.73f,-.91f,2,7,2);
        a.box("spine",-.68f,4.75f,-.41f,1,5,1);
        a.box("tip",-.55f,8.8f,-.36f,1,2,1);
        // 沿用已有角质纹理岛，避免重新排版影响膜翼图集
        var base=a.boxes.get(0);
        var shaft=a.boxes.get(1);
        var tip=a.boxes.get(2);
        a.boxes.subList(1,3).clear();
        a.boxes.add(new Box("spine",base.u,base.v,-.98f,6.22f,-.94f,2,7,2));
        for (int j=0;j<3;j++) a.boxes.add(new Box("spine",shaft.u,shaft.v,-.62f+.05f*j,13.15f+4.94f*j,-.45f,1,5,1));
        a.boxes.add(new Box("tip",tip.u,tip.v,-.48f,27.98f,-.43f,1,2,1));
        a.finish("chin_spine","head",0,1.45f,-2.6f,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            String id="wing_"+tag;
            a.pair(s,"shoulder",-.81f,-1.05f,-4.08f,8,3,6);
            a.pair(s,"wing_bone",6.1f,-.76f,-1.9f,13,1,3);
            a.pair(s,"wing_bone",18.4f,-.76f,-1.6f,8,1,3);
            a.pair(s,"wing_bone",21.7f,-1.65f,-2.3f,4,3,5);
            a.pair(s,"forearm",7.2f,-1.24f,-1.48f,8,1,2);
            a.finish(id,"body",s*4.2f,-2.0f,-5.9f,s);
            a.pair(s,"membrane_inner",-.84f,-.68f,-3.8f,27,1,25);
            a.finish(id+"_inner_canvas",id,0,0,0,s);
            a.pair(s,"forearm",-1.85f,-.83f,-1.37f,12,2,3);
            a.pair(s,"wing_bone",9.08f,-.65f,-.66f,14,1,2);
            a.pair(s,"wing_bone",22.45f,-.65f,-.4f,9,1,2);
            a.finish(id+"_outer",id,s*23.1f,-.1f,-.20f,s);
            a.pair(s,"membrane_outer",-3.75f,-.68f,-3.16f,36,1,16);
            a.finish(id+"_outer_canvas",id+"_outer",0,0,0,s);
            for(int j=0;j<4;j++){
                a.pair(s,"pinion",-.52f,-.49f,0,3,1,4);
                a.pair(s,"pinion",-.38f,-.47f,3.2f,2,1,3+(j%2));
                a.pair(s,"plume_tip",-.09f,-.44f,5.57f+(j%2),1,1,2);
                a.finish(id+"_plume_"+j,id,s*(3.9f+j*3.05f),-.56f,9.3f+j*.27f,s);
            }
            a.pair(s,"haunch",-1.36f,-2.38f,-1.8f,4,9,4);
            a.box("leg",-.94f,4.27f,-.91f,2,4,2);
            a.finish("leg_"+tag,"body",s*3.28f,2.2f,4.2f,s);
            a.box("leg",-.85f,-1.88f,-.77f,2,4,2);
            a.box("leg",-.54f,.88f,-.48f,1,5,1);
            a.box("toe",-.55f,5.38f,-2.36f,1,1,3);
            a.pair(s,"toe",.33f,5.45f,-1.97f,1,1,2);
            a.pair(-s,"toe",.4f,5.39f,-1.33f,1,1,2);
            a.finish("foot_"+tag,"leg_"+tag,s*.19f,6.34f,.12f,s);
        }
        a.box("pelt",-2.06f,-1.45f,-2,4,3,9);
        a.box("pelt",-1.5f,-1.15f,6.2f,3,2,6);
        a.finish("tail_root","body",0,-.86f,9.3f,0);
        // One ancient tail feather; retain the original center quill's UVs, outline and pivot.
        // The joined cuboids narrow one continuous feather, not three different feathers.
        a.boxes.add(new Box("tail_feather",1,99,-1.55f,-.46f,-1.6f,3,1,18));
        a.boxes.add(new Box("tail_feather",44,99,-1.24f,-.45f,14.31f,2,1,7));
        a.boxes.add(new Box("plume_tip",245,96,-.76f,-.42f,19.89f,1,1,4));
        a.finish("tail_feather_1","tail_root",0,-.15f,9f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    public static float membraneTension(float flight){return .32f+.68f*unit(flight);}
    /** Flight is wing extension (0 folded); beat boosts flapping, dive pitches the body;
     * erected opens the wing-feather tufts. These affect meshes only, never flight mechanics. */
    public static Pose pose(Section s,float age,float flight,float beat,float dive,float erected){
        float a=unit(flight),b=a*unit(beat),i=a*unit(dive),e=a*unit(erected);
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float sn=(float)Math.sin(t),cs=(float)Math.cos(t),sway=(float)Math.sin(.5*t);
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        switch(s.id){
            case "body" -> {p=.45f*i-.08f*b*cs; r=.065f*i*sway;y-=a*(1.45f+.39f*b*cs);}
            case "neck" -> p=.26f-.39f*a+.16f*i+.07f*b*cs;
            case "head" -> {p=-.26f+.28f*a-.31f*i;j=.075f*(1-a)*sway;}
            case "chin_spine" -> p=-.48f-1.68f*i;
            case "tail_root" -> p=.16f*(1-a)-.13f*a+.19f*i+.10f*b*sn;
            case "wing_n","wing_p" -> {
                j=s.side*(-1.27f*(1-a)-.20f*i+.055f*b*cs);
                r=s.side*(.08f*(1-a)-.115f*a+.90f*b*sn+.21f*i);
                p=-.08f*a+.12f*(1-a)+.08f*b*sn;
            }
            case "wing_n_outer","wing_p_outer" -> {
                j=s.side*(2.70f*(1-a)-.12f*i-.14f*b*sn);
                r=s.side*(.16f*(1-a)+.075f*a+.31f*b*(float)Math.sin(t-.72));
            }
            case "leg_n","leg_p" -> {p=-.28f-1.18f*a+.22f*i;j=.18f*s.side*a;y-=1.35f*a;z+=.80f*a;}
            case "foot_n","foot_p" -> {p=.34f+.93f*a-.12f*i;j=s.side*.08f;}
            default -> {
                if(s.id.equals("tail_feather_1")) {
                    j=s.side*(.085f+.06f*a+.046f*i);
                    p=.037f*Math.abs(s.side)+.044f*b*(float)Math.sin(t-s.side*.26);
                }else if(s.id.contains("_plume_")){
                    int k=s.id.charAt(s.id.length()-1)-'0';
                    p=-.1f+e*(.60f+.08f*k)+.07f*i+.08f*b*sn;
                    z*=.58f+.42f*a;
                    j=s.side*(-.16f+.04f*k-.13f*e);
                }else if(!s.id.endsWith("_canvas")) throw new IllegalArgumentException("Unexpected part "+s.id);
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
    /** Small visual perch compensation computed on the two feet, disabled in flight. */
    public static float groundOffset(float age,float flight,float beat,float dive,float erected){
        var parent=new java.util.HashMap<String,double[]>();
        parent.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            var m=combine(parent.get(s.parent),matrix(pose(s,age,flight,beat,dive,erected)));
            parent.put(s.id,m);
            if(!s.id.startsWith("foot_"))continue;
            for(var b:s.boxes)bottom=Math.max(bottom,m[7]+m[4]*(b.x+(m[4]>0?b.w:0))+m[5]*(b.y+(m[5]>0?b.h:0))+m[6]*(b.z+(m[6]>0?b.d:0)));
        }
        return (float)-bottom*(1-unit(flight));
    }
}
