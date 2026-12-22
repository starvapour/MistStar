package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.IdentityHashMap;

// 模型以 Y 向下、负 Z 朝前，行李随躯干俯身
public final class WoodlandPlatedBeastGeometry {
    private WoodlandPlatedBeastGeometry() {}
    public static final String ID="woodland_plated_beast";
    public static final int ATLAS=512,CYCLE=85;
    public static final float SCALE=1.36f, UPPER=10.45f, LOWER=9.72f, HIP=2.49f, SOLE=2.37f, FLOOR=23.0f;
    public static final float CROUCH_DROP=5.26f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz) {}
    public record Section(String id,String parent,float x,float y,float z,int kind,int limb,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class B {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        private record Rect(int x,int y,int w,int h){
            int right(){return x+w;} int bottom(){return y+h;}
            boolean covers(Rect r){return x<=r.x&&y<=r.y&&right()>=r.right()&&bottom()>=r.bottom();}
            boolean crosses(Rect r){return x<r.right()&&right()>r.x&&y<r.bottom()&&bottom()>r.y;}
        }
        static int width(Box b){return 2*(b.w+b.d)+1;}
        static int height(Box b){return b.d+b.h+1;}
        void box(String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
            boxes.add(new Box(mat,0,0,x,y,z,w,h,d,ix,iy,iz));
        }
        List<Section> mapped(){
            var list=new ArrayList<Box>();
            for(var s:sections)list.addAll(s.boxes);
            list.sort(Comparator.comparingInt((Box b)->Math.max(width(b),height(b))).thenComparingInt(b->width(b)*height(b)).reversed());
            var packed=new IdentityHashMap<Box,Box>();
            var open=new ArrayList<Rect>();open.add(new Rect(1,1,ATLAS-2,ATLAS-2));
            for(Box b:list){
                int wi=width(b),he=height(b),bestA=Integer.MAX_VALUE,bestB=Integer.MAX_VALUE;
                Rect opt=null;
                for(Rect f:open)if(f.w>=wi&&f.h>=he){
                    int r=Math.min(f.w-wi,f.h-he),s=Math.max(f.w-wi,f.h-he);
                    if(opt==null||r<bestA||r==bestA&&s<bestB){bestA=r;bestB=s;opt=f;}
                }
                if(opt==null)throw new IllegalStateException("Atlas overflow");
                Rect q=new Rect(opt.x,opt.y,wi,he);
                packed.put(b,new Box(b.material,q.x,q.y,b.x,b.y,b.z,b.w,b.h,b.d,b.ix,b.iy,b.iz));
                var next=new ArrayList<Rect>();
                for(Rect f:open){
                    if(!q.crosses(f)){next.add(f);continue;}
                    if(q.x>f.x)next.add(new Rect(f.x,f.y,q.x-f.x,f.h));
                    if(q.right()<f.right())next.add(new Rect(q.right(),f.y,f.right()-q.right(),f.h));
                    if(q.y>f.y)next.add(new Rect(f.x,f.y,f.w,q.y-f.y));
                    if(q.bottom()<f.bottom())next.add(new Rect(f.x,q.bottom(),f.w,f.bottom()-q.bottom()));
                }
                open.clear();
                for(int i=0;i<next.size();i++){
                    Rect f=next.get(i);boolean redundant=false;
                    for(int j=0;j<next.size();j++)if(i!=j&&next.get(j).covers(f)&&(!next.get(j).equals(f)||j<i)){redundant=true;break;}
                    if(!redundant)open.add(f);
                }
            }
            var result=new ArrayList<Section>();
            for(var s:sections)result.add(new Section(s.id,s.parent,s.x,s.y,s.z,s.kind,s.limb,s.boxes.stream().map(packed::get).toList()));
            return List.copyOf(result);
        }
        void box(String m,float x,float y,float z,int w,int h,int d){box(m,x,y,z,w,h,d,0,0,0);}
        void add(String id,String parent,float x,float y,float z,int kind,int limb){
            sections.add(new Section(id,parent,x,y,z,kind,limb,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static void center(B a,String m,int w,float y,int h,float z,int d){
        a.box(m,-.5f*w,y,z,w,h,d);
    }
    private static void side(B a,int k,String m,float x,float y,float z,int w,int h,int d){
        a.box(m,k>0?x:-x-w,y,z,w,h,d);
    }
    private static void arched(B a,int w,float y,int h,float z,int d,String m){
        center(a,m,w-5,y,3,z+1.12f,d-2);
        center(a,m,w-2,y+1.3f,4,z+.42f,d-1);
        center(a,m,w,y+3.32f,h-4,z,d);
        center(a,m,w-4,y+h-1.57f,3,z+.72f,d-1);
    }
    private static void mantle(B b,int width,float y,float z,int d,String mat){
        center(b,mat,width-6,y,2,z+1.44f,d-3);
        center(b,mat,width-3,y+1.1f,4,z+.69f,d-2);
        center(b,mat,width-1,y+2.52f,4,z+.25f,d-1);
        center(b,mat,width-6,y+2.14f,3,z+.12f,2);
        center(b,mat,width-5,y+2.57f,3,z+d-2.39f,2);
    }
    private static List<Section> build(){
        var a=new B();
        arched(a,19,-10.64f,17,-16.76f,17,"middle");
        arched(a,20,-10.06f,17,-3.33f,16,"middle");
        arched(a,18,-10.57f,15,9.03f,14,"rumpSkin");
        center(a,"skinShade",13,-.63f,8,-14.61f,31);
        mantle(a,23,-15.57f,-16.77f,12,"withers");
        mantle(a,22,-13.96f,-5.77f,11,"mantle");
        mantle(a,21,-13.67f,4.21f,11,"mantle");
        mantle(a,18,-13.08f,14.45f,8,"rumpCover");
        for(int side:new int[]{-1,1}){
            String[] m={"withers","mantle","mantle","rumpCover"};
            float[] x={8.53f,8.87f,8.32f,7.17f}, y={-9.81f,-8.67f,-8.52f,-8.35f}, z={-15.75f,-4.73f,5.42f,15.02f};
            for(int j=0;j<4;j++){
                int depth=j==3?7:9;
                side(a,side,m[j],x[j],y[j],z[j]+.12f,4,5,depth);
                side(a,side,m[j],x[j]+.47f,y[j]+3.66f,z[j]+.62f+(j==0?.19f:0),3,4,depth-1);
                side(a,side,"rim",x[j]+.12f,y[j]+5.58f,z[j]+1.38f,3,3,depth-2);
            }
        }
        a.add("trunk","",0,0,0,0,0);

        arched(a,15,-8.05f,12,-10.84f,13,"neck");
        mantle(a,17,-10.18f,-9.53f,10,"withers");
        center(a,"skinShade",10,-.48f,5,-10.23f,12);
        a.add("neck","trunk",0,-6.4f,-12.87f,1,0);

        arched(a,14,-7.03f,12,-10.36f,12,"head");
        mantle(a,15,-8.22f,-11.68f,11,"brow");
        center(a,"muzzle",12,-4.25f,6,-15.20f,9);
        center(a,"muzzle",10,-3.41f,5,-17.13f,6);
        center(a,"nose",8,-2.11f,3,-17.80f,3);
        a.box("lip",-4.51f,.53f,-17.39f,9,1,10,.08f,.13f,.06f);
        center(a,"neck",10,.82f,3,-16.84f,12);
        for(int side:new int[]{-1,1}){
            side(a,side,"cheek",4.70f,-3.2f,-13.74f,3,5,8);
            side(a,side,"brow",5.42f,-5.98f,-12.87f,3,2,7);
            a.box("orbit",(side>0?6.35f:-8.35f),-4.77f,-12.18f,2,3,3,.11f,.17f,.06f);
            a.box("iris",(side>0?7.14f:-9.14f),-4.26f,-11.80f,2,2,2,.51f,.14f,.09f);
        }
        a.add("head","neck",0,-.76f,-6.43f,2,0);

        for(int i=0;i<4;i++){
            int s=(i%2==0)?-1:1;boolean rear=i>=2;
            int w=rear?9:8;
            arched(a,w,-3.2f,10,rear?-4.54f:-3.48f,rear?9:8,"upper");
            center(a,"upper",w-2,3.25f,8,-3.04f,6);
            center(a,"legCap",w-1,-2.55f,5,-3.74f,7);
            a.add("upper"+i,"trunk",s*(rear?7.38f:8.12f),HIP,rear?13.6f:-11.65f,3,i);
            arched(a,7,-1.23f,8,-3.38f,7,"lower");
            center(a,"lower",5,4.08f,6,-2.54f,5);
            a.add("lower"+i,"upper"+i,0,UPPER,0,4,i);
            a.box("pad",-3.45f,-1.25f,-5.11f,7,4,7,.17f,.39f,.19f);
            a.box("sole",-3.2f,-.24f,-6.12f,6,3,7,.13f,.4f,.18f);
            a.box("sole",-3f,.36f,-6.62f,6,2,5,.18f,0,.19f);
            for(int j=0;j<3;j++)
                a.box("toe",-2.79f+j*1.86f,.46f,-6.90f+(j==1?-.27f:.21f),2,2,3,.20f,.09f,.17f);
            a.add("paw"+i,"lower"+i,0,LOWER,0,5,i);
        }
        arched(a,8,-3.84f,7,-1.47f,9,"rumpSkin");
        center(a,"rumpCover",6,-4.88f,4,-1.31f,6);
        a.add("rumpBase","trunk",0,-4.52f,20.49f,6,0);
        center(a,"rumpSkin",5,-2.42f,5,-1.18f,5);
        center(a,"rumpCover",3,-3.25f,3,-.87f,5);
        a.add("rumpTip","rumpBase",0,-.04f,6.43f,7,0);
        return a.mapped();
    }
    public static final List<Section> SECTIONS=build();
    static final List<Box> EYES=List.of(
            new Box("eye",45,45,8.18f,-4.1f,-12.21f,1,2,3,.44f,.08f,.09f),
            new Box("eye",45,45,-9.18f,-4.1f,-12.21f,1,2,3,.44f,.08f,.09f));
    // 行李放在第二片背甲上，左右扣带各绕过一侧
    static final List<Box> PACK=List.of(
            new Box("case",0,0,-7,-19.85f,-4,14,6,8,0,0,0),
            new Box("lid",0,16,-7.5f,-20.85f,-4.5f,15,1,9,0,0,0),
            new Box("strap",0,28,-5.5f,-21.15f,-4.67f,2,7,10,0,0,0),
            new Box("strap",0,28,3.5f,-21.15f,-4.67f,2,7,10,0,0,0),
            new Box("clasp",28,28,-1.5f,-20.5f,-5,3,3,1,0,0,0),
            new Box("handle",28,34,-2.5f,-21.72f,-1,5,1,2,0,0,0));
    private static double unit(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0.;}
    public static double crouch01(float c){double p=unit(c);return p*p*(3-2*p);}
    public static double phase(float age){double q=Float.isFinite(age)?(double)age/CYCLE:0.;return q-Math.floor(q);}
    private static double footPhase(double t,int i){double[] add={0.,.50,.67,.17};double q=t+add[i];return q-Math.floor(q);}
    public static double lift(float age,float crouch,float walk,int index){
        double p=footPhase(phase(age),index),amp=unit(walk)*(1-crouch01(crouch));
        double q=Math.max(0,Math.min(1,(p-.47)/.26));
        return (q==0||q==1)?0.:2.7*amp*Math.pow(Math.sin(q*Math.PI),2);
    }
    private static double[] leg(float age,float crouch,float walk,int index){
        double c=crouch01(crouch);
        double stride=3.26*unit(walk)*(1-c)*Math.sin(2*Math.PI*footPhase(phase(age),index))+.28*c*(index<2?1:-1);
        double dy=FLOOR-SOLE-HIP-CROUCH_DROP*c-lift(age,crouch,walk,index);
        double angle=Math.acos(Math.max(-1,Math.min(1,(dy*dy+stride*stride-UPPER*UPPER-LOWER*LOWER)/(2*UPPER*LOWER))));
        if(index<2)angle=-angle;
        double a=Math.atan2(stride,dy)-Math.atan2(LOWER*Math.sin(angle),UPPER+LOWER*Math.cos(angle));
        return new double[]{a,angle,-(a+angle)};
    }
    public static Pose pose(Section s,float age,float crouch,float walk){
        double p=phase(age),t=p*2*Math.PI,c=crouch01(crouch),w=unit(walk)*(1-c);
        int k=s.kind();double pitch=0,yaw=0,roll=0;
        if(k==0)return new Pose(0,(float)(CROUCH_DROP*c),0,0,0,0,true);
        if(k==1){pitch=.173*c+.022*w*Math.cos(t+.54);yaw=.029*w*Math.sin(t+.38);}
        if(k==2){pitch=.065*c+.029*w*Math.sin(t);yaw=.038*w*Math.sin(t+.84);roll=.018*w*Math.cos(t);}
        if(k>=3&&k<=5)pitch=leg(age,crouch,walk,s.limb())[k-3];
        if(k==6){pitch=-.049-.179*c;yaw=.058*w*Math.sin(t+.23);}
        if(k==7){pitch=-.069+.089*c;yaw=.072*w*Math.sin(t-.72);}
        return new Pose(s.x,s.y,s.z,(float)pitch,(float)yaw,(float)roll,true);
    }
}
