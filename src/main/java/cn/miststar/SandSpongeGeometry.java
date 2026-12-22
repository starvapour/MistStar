package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Sand-colored ground-hugging soft body. No holes, limbs, uptake or detached entities. */
public final class SandSpongeGeometry {
    private SandSpongeGeometry(){}
    public static final String ID="sand_sponge";
    public static final int ATLAS=256;
    public static final float SCALE=.0165f,CYCLE=32f;
    private static final int[] LEFT={-4,-6,-8,-9,-11,-11,-12,-13,-13,-14,-15,-15,-15,-14,-15,-16,-16,-15,-15,-15,-14,-14,-13,-12,-12,-12,-11,-12,-10,-9,-8,-7,-5,-3};
    private static final int[] RIGHT={4,6,8,9,10,11,12,13,13,14,13,14,15,15,14,13,13,14,14,15,15,14,13,13,12,12,12,11,10,8,7,6,5,3};
    private static final int[] KNOTS={0,5,10,15,20,25,30,34};
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    private static final class Atlas{
        final int[] sky=new int[ATLAS];
        final List<Box> boxes=new ArrayList<>();
        final List<Section> parts=new ArrayList<>();
        void cube(float x,float y,float z,int w,int h,int d,boolean lip){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;for(int b=q;b<=q+du;b++)t=Math.max(t,sky[b]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("UV packing overflow");
            for(int b=u;b<=u+du;b++)sky[b]=v+dv+1;
            boxes.add(new Box(lip?"lip":"flesh",u,v,x,y,z,w,h,d));
        }
    }
    private static List<Section> build(){
        Atlas a=new Atlas();
        for(int i=0;i<KNOTS.length-1;i++) {
            int lo=Math.max(0,KNOTS[i]-1),hi=Math.min(34,KNOTS[i+1]),d=hi-lo;
            int center=(lo+hi)/2;
            int W=34,H=6,x0=-17;
            boolean[][][] solid=new boolean[W][H][d];
            for(int z=0;z<d;z++){
                int k=z+lo;
                for(int q=LEFT[k];q<RIGHT[k];q++){
                    double nD=Math.abs((q-(LEFT[k]+RIGHT[k])*.5)/(RIGHT[k]-LEFT[k]) * 2);
                    double rip=(Math.sin(k*.66+q*.36)+.64*Math.sin(q*.51-k*.73))*.27;
                    double rise=(Math.sin(Math.PI*(k+.7)/34.6)*.70+.30)*(3.83*(1-nD*nD)+1.0) +rip;
                    // A little extra low fold rather than sea-sponge cuboid pores.
                    if(q>1&&q<7&&k>=10&&k<=15)rise-=.45;
                    if(q<-5&&k>=17&&k<=22)rise+=.33;
                    int h=Math.max(1,Math.min(5,(int)Math.round(rise)));
                    for(int y=0;y<h;y++)solid[q-x0][y][z]=true;
                }
            }
            // Greedy packed boxes preserve the organic asymmetric footprint.
            for(int z=0;z<d;z++)for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                if(!solid[x][y][z])continue;
                int w=1,h=1,t=1;
                while(x+w<W&&solid[x+w][y][z])w++;
                A:while(y+h<H){
                    for(int b=0;b<w;b++)if(!solid[x+b][y+h][z])break A;
                    h++;
                }
                B:while(z+t<d){
                    for(int b=0;b<w;b++)for(int c=0;c<h;c++)if(!solid[x+b][y+c][z+t])break B;
                    t++;
                }
                for(int b=0;b<w;b++)for(int c=0;c<h;c++)for(int k=0;k<t;k++)solid[x+b][y+c][z+k]=false;
                // Fractional offsets keep the overlapped seams off coplanar surfaces.
                float localZ=z+lo-center+i*.007f;
                float localX=x+x0+i*.011f;
                a.cube(localX,-y-h,localZ,w,h,t,y==0&&h==1);
            }
            a.parts.add(new Section("fold"+i,"",0,0,center-17,i,List.copyOf(a.boxes)));
            a.boxes.clear();
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();

    /** Decorative in-place surface pulse. Does not translate the entity or model any injury. */
    public static Pose pose(Section s,float age,float creep){
        double t=Float.isFinite(age)?(age%CYCLE)*Math.PI*2/CYCLE:0;
        double u=t-s.side()*.81;
        float c=Float.isFinite(creep)?Math.clamp(creep,0f,1f):0f;
        float x=s.x()+.25f*c*(float)Math.sin(u+.9);
        float z=s.z()+.18f*c*(float)Math.cos(u);
        float yaw=.008f*c*(float)Math.sin(u-1);
        float sx=1+.025f*c*(float)Math.cos(u+.25);
        float sy=1+.185f*c*(float)Math.sin(u);
        return new Pose(x,s.y(),z,0,yaw,0,sx,sy,1,true);
    }
}
