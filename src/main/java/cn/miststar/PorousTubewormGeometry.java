package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Shared visual model: tough soft tube with blind surface recesses, not open machinery. */
public final class PorousTubewormGeometry {
    private PorousTubewormGeometry() {}
    public static final String ID="porous_tubeworm";
    public static final int ATLAS=256;
    public static final float SCALE=3.85f;
    public static final float CYCLE=26f;
    private static final int X=16,Y=12,Z=12,OX=8,OY=6;

    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Segment(String id,String parent,float x,float y,float z,int phase,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    /** Local first removed cell; slope-aware depth in voxels. surface 0 dorsal, ±1 lateral. */
    public record Pocket(String segment,int surface,int x,int y,int z,int depth) {}

    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Box> local=new ArrayList<>();
        final List<Segment> parts=new ArrayList<>();
        final List<Pocket> pockets=new ArrayList<>();
        void add(String mat,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int k=1;
                for(int b=q;b<=q+du;b++)k=Math.max(k,skyline[b]);
                if(k<v){u=q;v=k;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overflow");
            for(int b=u;b<=u+du;b++)skyline[b]=v+dv+1;
            local.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
    }
    private static void segment(Atlas a,String id,String parent,float x,float y,float z,int phase,int base,
                                float[] widths,float[] heights,int[][] marks) {
        final int d=widths.length;
        byte[][][] fill=new byte[X][Y][Z];
        for(int k=0;k<d;k++){
            double cx=.24*Math.sin(phase*.7+k*.4);
            double cy=.13*Math.cos(phase*.9+k*.51);
            for(int i=0;i<X;i++)for(int j=0;j<Y;j++){
                double u=(i-OX+.5-cx)/widths[k],v=(j-OY+.5-cy)/heights[k];
                if(u*u+v*v<=1.0)fill[i][j][k]=1;
            }
        }

        for(int[] s:marks){
            int axis=s[0], first=s[1], start=s[2], wid=s[3], len=s[4], dep=s[5];
            for(int da=0;da<wid;da++)for(int dz=0;dz<len;dz++){
                // One missing corner and a half-depth neighbor avoid screw-hole symmetry.
                if(da!=0 && dz==len-1 && wid>1 && len>1)continue;
                int p=first+da,k=start+dz;
                int t=axis==0?0:axis>0?X-1:0;
                int step=axis>0?-1:1;
                if(axis==0){
                    while(t<Y && fill[p+OX][t][k]==0)t++;
                }else{
                    while(t>=0&&t<X&&fill[t][p+OY][k]==0)t+=step;
                }
                if((axis==0&&t>=Y)||t<0||t>=X)continue;
                int depth=dep-((da!=0||dz!=0)&&dep>1?1:0);
                int floor=t+depth*step;
                if(axis==0 && (floor+1>=Y||fill[p+OX][floor][k]!=1||fill[p+OX][floor+1][k]!=1))continue;
                if(axis!=0 && (floor+step>=X||floor+step<0||fill[floor][p+OY][k]!=1||fill[floor+step][p+OY][k]!=1))continue;
                for(int n=0;n<depth;n++){
                    if(axis==0)fill[p+OX][t+n][k]=0;
                    else fill[t+step*n][p+OY][k]=0;
                }
                if(axis==0)fill[p+OX][floor][k]=2;
                else fill[floor][p+OY][k]=2;
                a.pockets.add(new Pocket(id,axis,axis==0?p:t-OX,axis==0?t-OY:p,k+base,depth));
            }
        }

        // Merge every same-material x/y/z block; only the apertures create voids.
        for(int k=0;k<d;k++)for(int j=0;j<Y;j++)for(int i=0;i<X;i++){
            byte m=fill[i][j][k]; if(m==0)continue;
            int w=1,h=1,b=1;
            while(i+w<X&&fill[i+w][j][k]==m)w++;
            a0: while(j+h<Y){
                for(int q=0;q<w;q++)if(fill[i+q][j+h][k]!=m)break a0;
                h++;
            }
            a1: while(k+b<d){
                for(int q=0;q<w;q++)for(int r=0;r<h;r++)
                    if(fill[i+q][j+r][k+b]!=m)break a1;
                b++;
            }
            for(int q=0;q<w;q++)for(int r=0;r<h;r++)for(int t=0;t<b;t++)fill[i+q][j+r][k+t]=0;
            a.add(m==1?"skin":"pocket_floor",i-OX,j-OY,k+base,w,h,b);
        }
        a.parts.add(new Segment(id,parent,x,y,z,phase,List.copyOf(a.local)));
        a.local.clear();
    }
    private static Atlas build(){
        var a=new Atlas();
        segment(a,"mid","",0,-3.58f,0,0,-4,
            new float[]{4.6f,4.9f,5.05f,5.35f,5.27f,5.30f,5.24f,4.75f,4.72f},
            new float[]{3.4f,3.55f,3.59f,3.69f,3.7f,3.71f,3.6f,3.53f,3.49f},
            new int[][]{{0,-2,2,2,3,2},{0,1,5,2,2,2},{1,-1,2,1,2,2},{-1,-1,5,1,2,2}});
        segment(a,"fore","mid",-.10f,-.12f,-4.78f,-1,-7,
            new float[]{4.02f,4.19f,4.40f,4.75f,4.96f,4.82f,4.58f,4.49f,4.47f},
            new float[]{3.03f,3.18f,3.22f,3.36f,3.63f,3.61f,3.55f,3.51f,3.45f},
            new int[][]{{0,-1,2,2,3,2},{0,2,5,1,2,1},{-1,0,2,1,3,2}});
        segment(a,"cap","fore",.04f,.12f,-6.22f,-2,-5,
            new float[]{1.29f,2.55f,3.47f,3.88f,4.19f,4.24f,4.21f},
            new float[]{1.33f,2.15f,2.59f,2.95f,3.22f,3.26f,3.25f},
            new int[][]{{0,0,2,2,2,2},{1,-1,3,1,2,1}});
        segment(a,"aft","mid",.08f,-.05f,4.26f,1,-1,
            new float[]{4.66f,4.82f,4.96f,4.77f,4.69f,4.37f,4.19f,4.09f,4.0f},
            new float[]{3.54f,3.60f,3.62f,3.49f,3.52f,3.36f,3.30f,3.22f,3.2f},
            new int[][]{{0,0,2,2,2,2},{0,-2,5,2,2,1},{1,0,4,1,2,2},{-1,-1,3,1,2,1}});
        segment(a,"tip","aft",-.13f,.13f,6.89f,2,-1,
            new float[]{4.15f,4.10f,3.89f,3.78f,3.33f,2.65f,1.78f,.87f},
            new float[]{3.27f,3.24f,3.20f,3.08f,2.77f,2.34f,1.59f,.89f},
            new int[][]{{0,0,2,1,2,2},{-1,0,3,1,1,1}});
        return a;
    }
    private static final Atlas BUILT=build();
    public static final List<Segment> SEGMENTS=List.copyOf(BUILT.parts);
    public static final List<Pocket> POCKETS=List.copyOf(BUILT.pockets);

    /** Only a slow visual shape cycle. Inputs do not move or affect the entity in the world. */
    public static Pose pose(Segment s,float age,float flex){
        double t=Float.isFinite(age)?(age%CYCLE)*2.0*Math.PI/CYCLE:0;
        float w=Float.isFinite(flex)?Math.clamp(flex,0f,1f):0;
        double wave=t-.94*s.phase();
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,roll=0;
        float yaw=(float)(.066*Math.sin(1.7*s.phase())+.152*w*Math.sin(wave));
        if(s.phase()==0){y+=.12f*w*(float)Math.sin(t);yaw*=.57f;}
        else {
            pitch=.049f*w*(float)Math.cos(wave);
            roll=.014f*w*(float)Math.sin(wave+.7);
            z+=Math.signum(s.phase())*.13f*w*(float)Math.cos(wave);
        }
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
