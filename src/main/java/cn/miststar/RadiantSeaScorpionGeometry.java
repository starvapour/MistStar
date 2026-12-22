package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small later-era benthic arthropod; substrate plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class RadiantSeaScorpionGeometry {
    private RadiantSeaScorpionGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="radiant_sea_scorpion";
    public static final float SCALE=.168f;
    public static final int CYCLE=44;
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
    private static void carapace(Builder a,float y,float z,int w,int d) {
        a.box("jade_plate",-(w-2)*.5f,y,z,w-2,2,d);
        a.box("jade_curve",-w*.5f,y+.35f,z+1.10f,w,2,d-2);
        a.box("jade_ridge",-(w-6)*.5f,y-1.12f,z+.65f,w-6,2,d-2);
        a.box("rim",-(w+2)*.5f,y+1.23f,z+.42f,w+2,1,d-1);
    }
    private static List<Section> build(){
        var a=new Builder();
        a.box("mesh",-6.8f,-3.06f,-10,14,6,22);
        a.box("mesh",-5.91f,1.19f,-8.89f,12,3,18);
        a.box("soft",-5.1f,-2.45f,10.8f,10,5,8);
        a.box("soft",-5.18f,-1.63f,-14.8f,10,4,7);
        a.box("pale_brow",-4.7f,-3.8f,-13.95f,9,3,6);
        a.box("pale_brow",-3.85f,-3.1f,-16.4f,8,2,4);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_rim",2.64f,-2.75f,-16.4f,2,2,3);
            a.pair(s,"eye",3.18f,-2.17f,-16.64f,1,1,2);
        }
        a.finish("body","",0,-9,0,0);
        carapace(a,-4.55f,-10.8f,14,6);
        carapace(a,-4.62f,-5.02f,16,6);
        carapace(a,-4.48f,.61f,14,6);
        carapace(a,-4.15f,6.28f,12,6);
        carapace(a,-3.56f,11.8f,9,6);
        a.finish("plates","body",0,0,0,0);

        for(int s:new int[]{-1,1})for(int j=0;j<4;j++){
            String key="leg_"+(s<0?"n":"p")+j;
            a.pair(s,"joint",-.95f,-.87f,-1.42f,3,3,3);
            a.pair(s,"leg",1.43f,-1.25f,-.76f,5,2,2);
            a.pair(s,"leg",5.71f,-.52f,-.49f,3,2,2);
            a.pair(s,"knee",7.6f,-.25f,-.71f,2,2,2);
            a.finish(key,"body",(j==3?5.6f:6.55f)*s,.43f,-7.25f+j*5.25f,s);
            a.pair(s,"lower",-.52f,-.61f,-.58f,3,4,2);
            a.pair(s,"lower",1.36f,1.97f,-.43f,3,3,2);
            a.pair(s,"foot",3.55f,4.13f,-1.04f,2,2,2);
            a.finish(key+"_foot",key,8.72f*s,2.44f,0,s);
        }
        for(int s:new int[]{-1,1}){
            String id=s<0?"arm_n":"arm_p";
            a.box("joint",-1.15f,-1.07f,-2.42f,3,3,4);
            a.pair(s,"arm",-.57f,-.87f,-7.15f,3,2,6);
            a.pair(s,"arm",.91f,.02f,-10.12f,3,2,4);
            a.finish(id,"body",4.45f*s,1.0f,-12.5f,s);
            a.pair(s,"palm",-1.78f,-1.35f,-4.8f,5,3,6);
            a.pair(s,"grip",1.25f,-1.02f,-8,2,2,4);
            a.pair(s,"grip",.67f,-1.01f,-8.8f,2,1,2);
            a.pair(-s,"grip",.45f,-.84f,-7.12f,2,2,4);
            a.finish(id+"_claw",id,1.75f*s,.55f,-8.15f,s);
        }
        String parent="body";
        for(int i=0;i<6;i++){
            int w=7-i;
            String id="tail"+i;
            a.box("soft",-w*.5f+.18f,-1.7f,-1.25f,w,3,6);
            a.box("jade_tail",-w*.5f,-2.14f,-.38f,w,2,4);
            a.box("rim",-(w+1)*.5f,-1.82f,1.85f,w+1,1,2);
            a.finish(id,parent,0,i==0?-.58f:0,i==0?16f:4.20f,0);
            parent=id;
        }
        a.box("telson",-1.26f,-2.1f,-.73f,3,3,4);
        a.box("sting",-1.03f,-1.12f,2.54f,2,2,3);
        a.box("sting",-.47f,.02f,4.78f,1,2,2);
        a.box("sting",-.42f,.8f,6.25f,1,1,2);
        a.finish("sting","tail5",0,0,3.86f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float limit(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    /** All inputs are visual only. Shelter lowers the body, folds the feet, and stills the tail. */
    public static Pose pose(Section s,float age,float walk,float shelter){
        float q=limit(shelter),w=limit(walk)*(1-q),t=(float)(age*2*Math.PI/CYCLE);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        String id=s.id;
        if(id.equals("body"))y+=1.9f*q;
        else if(id.startsWith("leg_")){
            int k=id.charAt(5)-'0';
            float f=(float)Math.sin(t+(k%2==0?0:Math.PI)+(s.side<0?0:Math.PI));
            float lift=w*Math.max(0,f);
            if(id.endsWith("_foot")){
                rx=-.027f*lift;
                y-=1.13f*q;
                rz=-s.side*.21f*q;
            }else{
                ry=s.side*(.23f*(k-1.5f)+.14f*w*f);
                y-=.64f*lift+2.25f*q;
                x-=s.side*1.18f*q;
            }
        }else if(id.startsWith("tail")){
            int k=id.charAt(4)-'0';
            rx=(k<3?.095f:-.035f)*(1-q)-.026f*q;
            ry=(.028f+.047f*w)*(1-q)*(float)Math.sin(t-k*.38f)+.072f*q;
        }else if(id.startsWith("arm_")){
            if(id.endsWith("_claw"))ry=.10f*s.side*q;
            else {ry=s.side*(.16f+.035f*q+.06f*w*(float)Math.sin(t));rx=-.10f*q;}
        }else if(id.equals("sting"))rx=-.24f*(1-q)+.033f*w*(float)Math.sin(t);
        return new Pose(x,y,z,rx,ry,rz,true);
    }
    /** Geometric floor alignment (client model pixels only). */
    public static float groundOffset(float age,float walk,float shelter){
        var parent=new java.util.HashMap<String,double[]>();
        parent.put("",new double[]{1,0,0,0, 0,1,0,0, 0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            Pose p=pose(s,age,walk,shelter);
            double c=Math.cos(p.pitch),a=Math.sin(p.pitch),d=Math.cos(p.yaw),b=Math.sin(p.yaw),
                f=Math.cos(p.roll),g=Math.sin(p.roll);
            double[] r={f*d,f*b*a-g*c,f*b*c+g*a,p.x, g*d,g*b*a+f*c,g*b*c-f*a,p.y, -b,d*a,d*c,p.z};
            var m=parent.get(s.parent);
            var n=new double[12];
            for(int i=0;i<3;i++)for(int j=0;j<4;j++){
                int h=i*4;
                n[h+j]=m[h]*r[j]+m[h+1]*r[4+j]+m[h+2]*r[8+j]+(j==3?m[h+3]:0);
            }
            parent.put(s.id,n);
            for(var v:s.boxes){
                double y=n[7]+n[4]*(v.x+(n[4]>0?v.w:0))+n[5]*(v.y+(n[5]>0?v.h:0))+n[6]*(v.z+(n[6]>0?v.d:0));
                bottom=Math.max(bottom,y);
            }
        }
        return (float)-bottom;
    }
}
