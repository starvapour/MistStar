package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Four grounded visual limbs, articulated whiskers. +Y down, -Z forward. No behaviors. */
public final class StarlitWhiskerDrakeGeometry {
    private StarlitWhiskerDrakeGeometry() {}
    public static final String ID="starlit_whisker_drake";
    public static final int ATLAS=256, CYCLE=87, PER_SIDE=18;
    public static final float SCALE=1.085f, UPPER=8.25f, LOWER=8.0f, FLOOR=16.40f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz) {}
    public record Section(String id,String parent,float x,float y,float z,int kind,int leg,int strand,int link,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void b(String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++)top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++)sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d,ix,iy,iz));
        }
        void box(String m,float x,float y,float z,int w,int h,int d){b(m,x,y,z,w,h,d,0,0,0);}
        void add(String id,String parent,float x,float y,float z,int kind,int leg,int strand,int link){
            sections.add(new Section(id,parent,x,y,z,kind,leg,strand,link,List.copyOf(boxes)));
            boxes.clear();
        }
        void id(String id,String parent,float x,float y,float z,int kind){add(id,parent,x,y,z,kind,0,0,0);}
    }
    private static void band(Build b,String mat,int w,float y,int h,float z,int d){
        b.box(mat,-w*.5f,y,z,w,h,d);
    }
    private static void mass(Build a,int w,int d,float z,float top,int height,String mat){
        band(a,mat,w-4,top,2,z+.8f,d-2);
        band(a,mat,w-2,top+1,3,z+.22f,d-1);
        band(a,mat,w,top+3,height-5,z,d);
        band(a,mat,w-3,top+height-3,3,z+.55f,d-1);
    }
    private static void side(Build a,int k,String m,float x,float y,float z,int w,int h,int d){
        a.box(m,k>0?x:-x-w,y,z,w,h,d);
    }
    private static int len(int strand,int link){
        int row=(strand%18)/6, col=strand%6;
        return (link==0?3:link==1?4:link==2?4:3)+(row==0&&link>=1?1:0)+
             (row==1&&link>=2&&col%3==0?1:0)-(row==2&&link==0?1:0);
    }
    private static List<Section> build(){
        var a=new Build();
        mass(a,17,16,-15,-13,16,"shoulder");
        mass(a,18,16,-4,-11,15,"flank");
        mass(a,16,10,7,-11.8f,14,"rump");
        band(a,"belly",13,1,4,-11,25);
        band(a,"back",8,-13,3,-12,27);
        band(a,"back",5,-14,2,-11,25);
        a.id("body","",0,0,0,0);

        mass(a,14,14,-12,-7.5f,13,"neck");
        band(a,"belly",9,2,4,-11,12);
        a.id("neck","body",0,-7,-12,1);
        mass(a,15,12,-11,-6.6f,12,"head");
        band(a,"brow",13,-5.16f,4,-14.05f,12);
        band(a,"nose",12,-3.41f,4,-16.82f,9);
        band(a,"nose",10,-2.39f,3,-18.46f,5);
        band(a,"mouth",10,.22f,2,-17.98f,12);
        band(a,"chin",11,1.45f,2,-16.64f,13);
        for(int side:new int[]{-1,1}){
            side(a,side,"hingeSkin",5.24f,-3.9f,-15.18f,2,7,15);
            side(a,side,"eyeSeat",5.87f,-4.23f,-12.45f,2,4,5);
            side(a,side,"ocular",7.49f,-3.48f,-11.74f,1,3,3);
            side(a,side,"brow",7.31f,-4.08f,-12.52f,2,1,5);
            side(a,side,"nostril",4.18f,-2.18f,-18.16f,2,1,2);
        }
        a.id("head","neck",0,-1.9f,-9.2f,2);

        for(int i=0;i<4;i++){
            int k=i%2==0?-1:1;boolean rear=i>=2;
            mass(a,rear?9:8,rear?10:8,rear?-4.2f:-3.5f,-2.8f,10,rear?"rump":"shoulder");
            a.box("shin",-2.61f,3.1f,-2.6f,5,6,5);
            a.add("up"+i,"body",k*(rear?6.1f:7.5f),-.65f,rear?11.5f:-9.8f,3,i,0,0);
            mass(a,7,6,-2.96f,-1.78f,9,"shin");
            a.box("lower",-2.27f,4.27f,-2.24f,4,4,4);
            a.add("low"+i,"up"+i,0,UPPER,0,4,i,0,0);
            a.box("foot",-3.02f,-1.46f,-4.78f,6,3,6);
            a.box("foot",-2.75f,.26f,-5.64f,5,2,6);
            for(int j=0;j<3;j++)
                a.b("toe",-2.88f+j*1.83f,.3f,-6.31f+(j==1?-.41f:.15f),2,2,3,.12f,.04f,.07f);
            a.add("pad"+i,"low"+i,0,LOWER,0,5,i,0,0);
        }
        int[] widths={11,9,7,5,3},lengths={8,7,7,6,5};
        String parent="body";
        for(int i=0;i<5;i++){
            int n=lengths[i],w=widths[i];
            if(w>3){
                band(a,"tail",w,-w*.34f,-0+w-1,-1.4f,n+2);
                band(a,"back",w-2,-w*.51f,3,-1f,n+1);
            }else a.box("tail",-1.42f,-1.52f,-1.15f,3,3,n+2);
            a.add("tail"+i,parent,0,i==0?-5.4f:0f,i==0?14.8f:lengths[i-1],6,i,0,0);
            parent="tail"+i;
        }

        // Three staggered tiers of six long, physical whiskers per cheek; 36 independently rooted strands.
        for(int j=0;j<2*PER_SIDE;j++){
            int side=j<PER_SIDE?-1:1,row=(j%PER_SIDE)/6,col=j%6;
            String prev="head";
            for(int n=0;n<4;n++){
                int l=len(j,n);
                float slim=.340f+n*.022f+(row==2?.012f:0f);
                a.b(row==0?"whiskerPale":"whisker",-.5f,-.63f,-.5f,1,l+1,1,slim,.02f,slim);
                // A pin is a narrow contiguous patch of the shaft, not a terminal drip or particle.
                if((j+n)%4==1&&n>0&&((j*7+n)%6!=0))
                    a.b("pin",-.5f,l*.4f-.49f,-.5f,1,1,1,slim-.051f,.20f,slim-.051f);
                float x=n==0?side*(6.3f+(.16f*row)):0;
                float y=n==0?-3.05f+2.33f*row+(col%2)*.19f:len(j,n-1);
                float z=n==0?-14.62f+2.38f*col+.32f*row:0;
                String id="w"+j+"_"+n;
                a.add(id,prev,x,y,z,7,side,j,n);
                prev=id;
            }
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static final String POINT_MASK="textures/entity/starlit_whisker_drake_whisker_points.png";
    public static final float PIN_OPACITY=.44f;
    public static boolean showPointLayer(boolean enabled){return enabled;}
    /** A normalized design walk, not behavior/controller. phase can repeat or be taken from any visual-age input. */
    public static double phase(float age){return Float.isFinite(age)?(age/CYCLE-Math.floor(age/CYCLE)):0;}
    public static double stepLift(double p,int i){
        double[] shift={0.,.5,.68,.18};
        double h=p+shift[i];h-=Math.floor(h);
        double u=Math.max(0,Math.min(1,(h-.46)/.27));
        return (u==0||u==1)?0:2.7*Math.sin(Math.PI*u)*Math.sin(Math.PI*u);
    }
    private static double[] leg(double p,int i,double stride,double rest){
        double[] shift={0.,.5,.68,.18};
        double z=2.79*Math.sin(2*Math.PI*(p+shift[i]))*stride+.09+(i<2?-2.8:3.7)*rest;
        double y=FLOOR-2.26+.65-stepLift(p,i)*stride-DROP*rest;
        double a=Math.acos(Math.max(-1,Math.min(1,(y*y+z*z-UPPER*UPPER-LOWER*LOWER)/(2*UPPER*LOWER))));
        if(i<2)a=-a;
        double h=Math.atan2(z,y)-Math.atan2(LOWER*Math.sin(a),UPPER+LOWER*Math.cos(a));
        return new double[]{h,a};
    }
    public static final float DROP=5.45f;
    public static Pose pose(Section s,float age){return pose(s,age,1,0,0);}
    public static Pose pose(Section s,float age,float stride,float rest,float strain){
        stride*=1-rest;
        double p=phase(age),t=p*2*Math.PI;
        int k=s.kind,i=s.leg;
        double pitch=0,yaw=0,roll=0;
        if(k==1){pitch=.018*Math.sin(t+.42);yaw=.032*Math.cos(t);}
        if(k==2){pitch=-.023*Math.sin(t+.08);yaw=.042*Math.sin(t+.29);roll=.035*Math.sin(t-.22);}
        if(k>=3&&k<=5){double[] q=leg(p,i,stride,rest);pitch=k==3?q[0]:k==4?q[1]:-(q[0]+q[1]);}
        if(k==6){pitch=-.034+.018*Math.sin(t-i*.69);yaw=(.045+i*.014)*Math.sin(t-i*.58);}
        if(k==7){
            int r=(s.strand%18)/6,c=s.strand%6,j=s.link;
            if(j==0){
                roll=-i*((r==0?.55:r==1?.36:.225)+.042*Math.sin(c*.93)+.054*Math.sin(t-.41*c));
                pitch=.135*(c-2.5)/2.5 + .052*Math.sin(t-.37*c+r);
            }else{
                roll=i*(.145-.022*r+.061*Math.sin(t-.25*c-.71*j));
                pitch=.038*Math.sin(c+1.7*r)+.035*Math.sin(t-.4*c-.67*j);
            }
        }
        float y=s.y,z=s.z;
        if(k==0)y=-FLOOR+rest*DROP;
        if(k==1){pitch+=.127*rest-.125*strain;y+=.78f*rest;z-=1.7f*strain;}
        if(k==2){pitch+=.052*rest-.1*strain;y+=.42f*rest;yaw+=.005*rest;}
        if(k==6)yaw*=.66;
        if(k==1 || k==2)yaw*=.71;
        if(k==7 && s.link==0){
            roll+=i*.036;
            // Whiskers fan against the ground as the neck drops.
            int r=(s.strand%18)/6;
            roll-=i*rest*(.025+.04*r);
            pitch+=.635*rest;
        }
        return new Pose(s.x,y,z,(float)pitch,(float)yaw,(float)roll,true);
    }
}
