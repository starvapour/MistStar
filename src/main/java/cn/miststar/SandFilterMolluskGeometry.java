package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Broad and soft, capable of a visual substrate roll; +Y down, -Z forward. Model pixels before SCALE. */
public final class SandFilterMolluskGeometry {
    private SandFilterMolluskGeometry() {}
    public static final String ID="sand_filter_mollusk";
    public static final int ATLAS=256, CYCLE=76;
    public static final float SCALE=.88f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++) top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++) sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    // One conservative three-slit layout for staging; not a claim about exact count, placement
    // or internal anatomy. Local +Y faces the water below. The roof stays part of the mantle.
    private record Pocket(float x,float z,int length,float offset){}
    private static final List<Pocket> POCKETS=List.of(
        new Pocket(-6.44f,-5.82f,8,-.34f), new Pocket(.12f,-7.82f,11,.05f),
        new Pocket(6.66f,-4.82f,9,.36f));
    private static final int FIRST_LIP=10;
    private static float foldCentre(int segment){return segment==0?-.12f:segment==1?.12f:.03f;}
    private static int segmentLength(Pocket p,int segment){return segment==1?p.length-4:2;}
    private static void chord(Build a,String m,int w,int d,int y,int h,float dx,float dz,boolean ventral){
        for(int z=-d;z<d;z+=2){
            int depth=Math.min(2,d-z);
            int shapeY=m.equals("recessWall")?1:y;
            double u=(z+.5*depth)/(d-.25);
            int r=Math.max(2,(int)Math.round(w*Math.sqrt(Math.max(.08,1-u*u))+
                    .58*Math.sin(.62*z+.12*shapeY)+.36*Math.cos(.79*z)));
            float centre=dx+.65f*(float)Math.sin(z*.27+shapeY*.11);
            // Retain the approved tier's exact lateral exterior where we carve the underside.
            float left=centre-r,q=z+dz;
            if(!ventral){a.box(m,left,y,q,2*r,h,depth);continue;}
            for(int j=0;j<depth;j++){
                float at=q+j;
                int[] starts=new int[3],ends=new int[3];int n=0;
                for(Pocket v:POCKETS){
                    // A pocket carves the local interior only, never an exterior profile edge.
                    if(at+.50f<v.z||at+.50f>=v.z+v.length)continue;
                    float x=at+.50f-v.z;
                    float fc=foldCentre(x<2?0:x<v.length-2?1:2);
                    int cut=Math.round(v.x+fc-left-1.5f);
                    if(cut<1||cut+3>=2*r)throw new IllegalStateException("Pocket exceeds mantle");
                    starts[n]=cut;ends[n]=cut+3;n++;
                }
                int beg=0;
                for(int k=0;k<n;k++){
                    if(starts[k]<=beg)throw new IllegalStateException("Separated pockets required");
                    a.box(m,left+beg,y,at,starts[k]-beg,h,1);
                    beg=ends[k];
                }
                a.box(m,left+beg,y,at,2*r-beg,h,1);
            }
        }
    }
    private static void lip(Build a,int i,int side){
        Pocket v=POCKETS.get(i);
        float z=0;
        for(int segment=0;segment<3;segment++){
            int depth=segmentLength(v,segment);
            // The mobile shoulder deliberately overlaps the stationary soft wall behind its
            // exposed edge. It is anchored into the roof, not an extra slit beside the lip.
            float taper=segment==1?0:.091f;
            float x=foldCentre(segment)+side*(-taper)+(side<0?-2:0);
            a.box("softVentralLip",x,1.90f,z,2,2,depth);
            z+=depth;
        }
        a.finish("ventral_"+i+(side<0?"_left":"_right"),"root",v.x,0,v.z,
            FIRST_LIP+2*i+(side<0?0:1));
    }
    private static List<Section> build(){
        var a=new Build();
        // Core soft body with a shared soft ceiling and three short, recessed underside apertures.
        chord(a,"dorsalCap",9,10,-6,1,-.35f,-.88f,false);
        chord(a,"dorsal",12,13,-5,2,-.18f,-.96f,false);
        chord(a,"dermis",14,15,-3,2,-.23f,-.21f,false);
        chord(a,"skirtCore",15,17,-1,2,-.12f,.13f,false);
        chord(a,"underSkin",14,16,1,1,.26f,.33f,false);
        chord(a,"recessWall",14,16,2,1,.26f,.33f,true);
        chord(a,"sole",11,13,3,1,.12f,.18f,true);
        // Exactly two small dorsally placed eyes, below the highest part of the soft mantle.
        a.box("eyeSeat",-4.69f,-5.23f,-12.29f,2,1,2);
        a.box("eyeSeat",2.84f,-5.27f,-12.37f,2,1,2);
        a.box("dorsalEye",-4.12f,-5.61f,-12.12f,1,1,1);
        a.box("dorsalEye",3.32f,-5.67f,-12.21f,1,1,1);
        a.finish("mantle","root",0,0,0,-1);
        for(int i=0;i<4;i++){
            int s=i%2==0?-1:1;
            float z=i<2?-6.49f:7.17f;
            a.box("fringe",s<0?-4.72f:-2.28f,-1.17f,-3.67f,7,2,8);
            a.box("fringe",s<0?-6.31f:.21f,-.61f,-2.19f,6,2,5);
            a.box("dermis",s<0?-3.36f:-1.67f,-1.88f,-2.77f,5,1,6);
            a.box("underSkin",s<0?-4.37f:-1.57f,.84f,-2.91f,6,1,6);
            a.finish("fold"+i,"root",s*(i<2?10.14f:8.91f),.06f,z,i);
        }
        for(int i=0;i<POCKETS.size();i++){lip(a,i,-1);lip(a,i,1);}
        a.sections.add(0,new Section("root","",0,0,0,-2,List.of()));
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static final double STOP=.86;
    private static double unit(float a){return Float.isFinite(a)?Math.min(1,Math.max(0,a)):0;}
    public static double phase(float turn){
        double q=Math.min(1,unit(turn)/STOP);
        return q*q*(3-2*q);
    }
    private static Pose local(Section s,float age,float turn){
        double t=(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        double q=phase(turn),a=Math.sin(Math.PI*q);
        if(q==0||q==1)a=0;
        if(s.index<0)return new Pose(s.x,s.y,s.z,0,0,0,true);
        if(s.index>=FIRST_LIP){
            int index=s.index-FIRST_LIP,side=index%2==0?-1:1;
            double wave=.5+.5*Math.sin(t+POCKETS.get(index/2).offset);
            double ease=wave*wave*(3-2*wave);
            float clearance=.14f+.745f*(float)ease;
            return new Pose(s.x+side*clearance,s.y,s.z,0,0,0,true);
        }
        int i=s.index,side=i%2==0?-1:1;
        float y=(float)(s.y-.15*a*(.5+.5*Math.sin(t-i*.7)));
        float r=(float)(side*a*(.057+.059*Math.sin(t+i*.69)));
        return new Pose(s.x,y,s.z,0,0,r,true);
    }
    /** Model-only rollover. Extremal support computed from actual geometry; an exact settled plateau. */
    public static Pose pose(Section s,float age,float turn){
        if(!s.id.equals("root"))return local(s,age,turn);
        float r=(float)(Math.PI*phase(turn));
        double sx=Math.sin(r),cy=Math.cos(r),low=-1e8;
        for(var sec:SECTIONS){
            if(sec.index==-2)continue;
            var p=local(sec,age,turn);
            double sn=Math.sin(r+p.roll),cs=Math.cos(r+p.roll);
            double b0=sx*p.x+cy*p.y;
            for(var b:sec.boxes()){
                double y=b0+sn*b.x+cs*b.y+Math.max(0,sn*b.w)+Math.max(0,cs*b.h);
                low=Math.max(low,y);
            }
        }
        return new Pose(0,(float)(-low),0,0,0,r,true);
    }
}
