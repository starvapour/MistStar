package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Block sections derived from the 0.1.0 axial stations. Origin at the middle of the trunk. */
public final class SwellbackWhaleGeometry {
    private SwellbackWhaleGeometry(){}
    public static final float SCALE=2f;
    public static final int ATLAS=512;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    private static final class Build{
        final int[] sky=new int[ATLAS];
        final List<Section> all=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void add(String material,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=d+h,u=1,v=ATLAS;
            for(int i=1;i+du<ATLAS;i++){
                int depth=1;
                for(int n=i;n<=i+du;n++)depth=Math.max(depth,sky[n]);
                if(depth<v){u=i;v=depth;}
            }
            if(v+dv>=ATLAS)throw new IllegalStateException("hide atlas full");
            for(int n=u;n<=u+du;n++)sky[n]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void band(String m,int r,float y,float z,int h,int d){add(m,-r,y,z,2*r,h,d);}
        void pair(int s,String m,float x,float y,float z,int w,int h,int d){add(m,s<0?-x-w:x,y,z,w,h,d);}
        void close(String name,String parent,float x,float y,float z,int side){
            all.add(new Section(name,parent,x,y,z,side,List.copyOf(boxes)));boxes.clear();
        }
        void barrel(int r,int top,int bottom,float z,int d){
            int step=Math.min(3,r/3),depth=Math.min(2,top/3);
            band("crown",r-step*2,-top,z,depth,d);
            band("back",r-step,-top+depth,z,Math.max(1,top-depth-3),d);
            band("hide",r,-3,z,6,d);
            band("wash",r-1,3,z,bottom-4,d);
            band("belly",r-step-2,bottom-1,z,2,d);
        }
    }
    private static List<Section> build(){
        var b=new Build();
        b.barrel(9,7,5,-39,3);b.barrel(12,9,7,-36,4);
        b.barrel(15,11,9,-32,6);b.barrel(16,13,10,-26,7);
        b.barrel(17,14,10,-19,10);b.barrel(16,13,10,-9,9);
        b.barrel(14,11,9,0,7);b.barrel(12,9,8,7,6);
        b.band("back",6,-3.18f,-40.6f,5,3);
        b.band("lip",7,1.23f,-40.13f,1,4);
        b.band("chin",6,2.17f,-39.84f,2,4);
        for(int s:new int[]{-1,1}){
            b.pair(s,"lip",8.22f,1.16f,-39.14f,1,1,4);
            b.pair(s,"lip",11.18f,1.24f,-36.2f,1,1,5);
            b.pair(s,"orbit",11.68f,-3.6f,-34.76f,2,5,4);
            b.pair(s,"eye",13.3f,-2.72f,-34.4f,1,3,3);
            b.pair(s,"back",11.27f,-4.02f,-35.4f,3,1,5);
            b.pair(s,"back",14.22f,-6.92f,-31.68f,1,4,6);
            b.pair(s,"hide",15.47f,-1.91f,-25.35f,1,4,9);
            b.pair(s,"finRoot",14.4f,2.2f,-19.5f,3,4,10);
            b.pair(s,"wash",13.55f,6.14f,-23.1f,2,2,13);
        }
        b.close("trunk","",0,0,0,0);
        for(int s:new int[]{-1,1}){
            b.pair(s,"fin",-.66f,-1.6f,-5.92f,5,3,12);
            b.pair(s,"fin",3.68f,-.96f,-4.7f,4,2,12);
            b.pair(s,"fin",7.43f,-.73f,-2.56f,3,2,11);
            b.pair(s,"finTip",10.22f,-.21f,1.84f,2,1,8);
            b.pair(s,"finTip",12.08f,-.07f,5.85f,2,1,5);
            b.close(s>0?"finP":"finN","trunk",s*13.88f,4.32f,-13.12f,s);
        }
        b.band("back",8,-7.13f,-2.26f,4,8);
        b.band("hide",10,-3.71f,-2.36f,9,8);
        b.band("wash",7,4.42f,-1.97f,3,8);
        b.band("back",5,-5.19f,4.6f,4,7);
        b.band("hide",7,-2.31f,4.34f,6,8);
        b.band("wash",5,3.05f,5.26f,3,7);
        b.close("stem","trunk",0,.22f,12,0);
        b.band("hide",5,-3.88f,-2.42f,8,8);
        b.band("hide",4,-2.74f,4.81f,6,7);
        b.band("wash",3,2.37f,3.12f,2,7);
        b.close("joint","stem",0,.07f,11,0);
        b.band("tail",4,-2.12f,-2.31f,5,17);
        for(int s:new int[]{-1,1}){
            b.pair(s,"tail",3.65f,-2.02f,-2.61f,5,5,19);
            b.pair(s,"tail",8.48f,-1.73f,-2.46f,6,4,21);
            b.pair(s,"tail",14.24f,-1.56f,-1.81f,5,4,21);
            b.pair(s,"tail",18.93f,-1.03f,-.37f,5,3,20);
            b.pair(s,"tail",23.77f,-.94f,1.04f,4,3,19);
            b.pair(s,"rim",27.54f,-.64f,3.32f,4,2,17);
            b.pair(s,"rim",31.36f,-.47f,5.97f,2,2,13);
            b.pair(s,"rim",33.24f,.03f,9.27f,2,1,7);
            b.pair(s,"rim",5.21f,-2.23f,-2.37f,8,1,4);
            b.pair(s,"rim",13.1f,-1.87f,-1.74f,5,1,5);
        }
        b.close("fluke","joint",0,.09f,10,0);
        return List.copyOf(b.all);
    }
    public static final List<Section> SECTIONS=build();
    public static Pose pose(Section s,float phase,float slap,float weak){
        double t=phase*Math.PI*2;
        double f=1-.77*weak;
        double pitch=0,yaw=0,roll=0;
        if(s.id.startsWith("fin"))roll=s.side*(.36+f*.073*Math.sin(t)+slap*.08+weak*(.025*Math.sin(t*4)-.23));
        if(s.id.equals("stem")){pitch=.068*f*Math.sin(t)+slap*.11;yaw=.018*f*Math.sin(t-.12);}
        if(s.id.equals("joint")){pitch=.11*f*Math.sin(t-.51)+slap*.19;yaw=.024*f*Math.sin(t-.52);}
        if(s.id.equals("fluke")){pitch=.12*f*Math.sin(t-.94)+slap*.25+weak*.021*Math.sin(t*3);roll=.017*Math.sin(t);}
        return new Pose(s.x,s.y,s.z,(float)pitch,(float)yaw,(float)roll);
    }
}
