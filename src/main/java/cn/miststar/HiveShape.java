package cn.miststar;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

// 半格网格的同一份实体填充同时决定像素面、射线和落脚区间
final class HiveShape {
    static final int N=EclipseColony.WIDTH*2,H=EclipseColony.HEIGHT*2;
    private static final byte[] cells=new byte[N*N*H];
    private record Part(float[] from,float[] to,java.util.Map<String,Face> faces) {}
    private record Face(String texture) {}
    private record Model(Part[] elements) {}

    static int at(int x,int y,int z) {
        if (x<0 || x>=N || z<0 || z>=N || y<0 || y>=H) return -1;
        return cells[(z*N+x)*H+y]-1;
    }

    private static void set(int x,int y,int z,int tile) {
        cells[(z*N+x)*H+y]=(byte)(tile+1);
    }

    static {
        // 按浮巢轮廓横向三倍、纵向两倍细分，保留四叶外缘与主轴比例
        try (var in=HiveShape.class.getResourceAsStream("/assets/miststar/assembly/eclipse_colony.json");
             var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            for (var part:new Gson().fromJson(reader,Model.class).elements) {
                String id=part.faces.values().iterator().next().texture;
                if (id.equals("#bark") || id.equals("#crown") || id.equals("#moss")) continue;
                for (int x=(int)(part.from[0]*6);x<part.to[0]*6;x++)
                    for (int z=(int)(part.from[2]*6);z<part.to[2]*6;z++)
                        for (int y=(int)(part.from[1]*4)-8;y<part.to[1]*4-8;y++)
                            set(x,y,z,id.equals("#sac")?5:id.equals("#soil")?8:0);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        for (int x=0;x<N;x++) for (int z=0;z<N;z++) sculpt(x,z);
        forest();
    }

    private static void sculpt(int x,int z) {
        double dx=x+.5-N/2,dz=z+.5-N/2;
        double r=Math.hypot(dx,dz),angle=Math.atan2(dz,dx);
        double along=Math.abs(dx)+Math.abs(dz),across=Math.abs(dx)-Math.abs(dz);
        // 气泡沿斜向主脉成群隆起，每群由暗色褶皱围合
        double bubble=Math.cos(along*.51)*Math.cos(across*.55)+.32*Math.sin(across*.63+along*.23);
        int low=H,high=-1;
        for (int y=0;y<42;y++) {
            if (at(x,y,z)==5) { low=Math.min(low,y); high=y; }
        }
        if (high>=0) {
            int lift=bubble>.65?1:bubble<-.7?-1:0;
            // 宽囊边缘留一圈较平缓的落脚带
            if (Math.max(Math.abs(dx),Math.abs(dz))>40) lift=0;
            if (lift<0 && high-low>3) set(x,high--,z,-1);
            if (lift>0) high++;
            boolean vein=Math.abs(across)<1.1 || Math.abs(Math.sin((along-.68*Math.abs(across))*.32))<.14;
            for (int y=low;y<=high;y++) {
                int shade=vein || bubble>.77 && y>=high-1?6:bubble<-.44 || y<low+2?7:5;
                set(x,y,z,shade);
            }
        }
        // 螺脊绕壳攀升，脊下留凹口，夹层露出不连续的矿脉
        if (r<19) {
            for (int y=0;y<41;y++) {
                if (at(x,y,z)!=0) continue;
                double phase=y*.69-angle*3+r*.12;
                double ridge=Math.sin(phase);
                int layer=ridge>.57?1:ridge<-.7?2:0;
                if (layer==1 && Math.sin(5*angle+y*.29)>.8) layer=3;
                if (r>6 && Math.cos(6*angle+y*.16)>.91 && ridge<-.5) layer=4;
                set(x,y,z,layer);
                if (r>2 && ridge>.7) {
                    int u=x+(int)Math.round(dx/r),v=z+(int)Math.round(dz/r);
                    if (at(u,y,v)<0) set(u,y,v,layer);
                }
            }
            if (r<13.7+Math.sin(5*angle)*.8) {
                int top=r<9 || dx<0 && r<12?43:42;
                for (int y=38;y<=top;y++)
                    set(x,y,z,y==top?(r>12.5?15:9):y>=top-1?8:y==38?1:14);
            }
        }
    }

    private static void forest() {
        // 林下通道、错层小冠和顶端落脚面
        tree(-4,-2,12,5,0);
        tree(5,-6,10,4,1);
        tree(4,6,9,4,2);
        tree(-8,5,8,3,3);
        tree(-1,-10,7,3,4);
        for (int i=0;i<19;i++) {
            double angle=i*2.4;
            int x=N/2+(int)Math.round(11*Math.cos(angle)),z=N/2+(int)Math.round(11*Math.sin(angle));
            int y=44;
            while (at(x,y-1,z)<0) y--;
            if (at(x,y,z)<0) set(x,y,z,i%4==0?14:12+i%2);
        }
    }

    private static void tree(int dx,int dz,int height,int radius,int seed) {
        int x=N/2+dx,z=N/2+dz,top=44+height;
        for (int u=x;u<x+2;u++) for (int v=z;v<z+2;v++)
            for (int y=43;y<top-2;y++) set(u,y,v,10);
        for (int side:new int[]{-1,1}) {
            int y=top-5+(side+1)/2;
            for (int i=1;i<=radius-1;i++) set(x+side*i,y,z+1,10);
        }
        for (int y=top-4;y<top;y++) {
            int width=radius-(y==top-1?1:0);
            for (int i=-width;i<=width;i++) for (int k=-width;k<=width;k++) {
                int u=x+i,v=z+k;
                if (at(u,y,v)==10 || Math.abs(i)+Math.abs(k)>width*1.6+((i^k^seed)&1)) continue;
                set(u,y,v,y>=top-2 && (i*7+k+seed)%4!=0?13:12);
            }
        }
    }
}
