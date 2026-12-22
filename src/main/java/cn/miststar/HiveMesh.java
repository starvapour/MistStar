package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import static cn.miststar.HiveShape.*;

final class HiveMesh {
    private record Point(float x,float y,float z,float u,float v) {}
    private record Quad(Point a,Point b,Point c,Point d,int nx,int ny,int nz) {
        void emit(Point v,PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
            out.addVertex(pose,v.x,v.y,v.z).setColor(-1).setUv(v.u,v.v).setOverlay(overlay)
                    .setLight(light).setNormal(pose,nx,ny,nz);
        }
    }
    private static final Quad[] faces=bake();

    static void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
        for (var f:faces) {
            f.emit(f.a,pose,out,light,overlay);
            f.emit(f.b,pose,out,light,overlay);
            f.emit(f.c,pose,out,light,overlay);
            f.emit(f.d,pose,out,light,overlay);
        }
    }

    // 循环置换坐标，切面上沿两轴合并同材质，跨图块时重新开始取样
    private static int sample(int axis,int s,int u,int v) {
        return switch (axis) {
            case 0 -> at(s,u,v);
            case 1 -> at(v,s,u);
            default -> at(u,v,s);
        };
    }

    private static Quad[] bake() {
        var result=new ArrayList<Quad>();
        var mask=new int[N*N];
        for (int axis=0;axis<3;axis++) for (int sign:new int[]{1,-1}) {
            int width=axis==0?H:N,height=axis==2?H:N;
            for (int s=0;s<(axis==1?H:N);s++) {
                for (int v=0;v<height;v++) for (int u=0;u<width;u++) {
                    int tile=sample(axis,s,u,v);
                    if (tile>=0 && sample(axis,s+sign,u,v)>=0) tile=-1;
                    if (tile==10 && axis==1) tile=11;
                    mask[v*N+u]=tile;
                }
                for (int v=0;v<height;v++) for (int u=0;u<width;u++) {
                    int i=v*N+u,tile=mask[i];
                    if (tile<0) continue;
                    int w=1,h=1;
                    while ((u+w)%8!=0 && mask[i+w]==tile) w++;
                    rows:while ((v+h)%8!=0) {
                        for (int k=0;k<w;k++) if (mask[i+h*N+k]!=tile) break rows;
                        h++;
                    }
                    for (int row=0;row<h;row++) Arrays.fill(mask,i+row*N,i+row*N+w,-1);
                    float depth=(s+(sign>0?1:0))*.5f;
                    var a=point(axis,depth,u,v,tile,0,0);
                    var b=point(axis,depth,u,v,tile,w,0);
                    var c=point(axis,depth,u,v,tile,w,h);
                    var d=point(axis,depth,u,v,tile,0,h);
                    result.add(new Quad(a,sign>0?b:d,c,sign>0?d:b,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0));
                }
            }
        }
        return result.toArray(Quad[]::new);
    }

    private static Point point(int axis,float depth,int u,int v,int tile,int du,int dv) {
        float a=(u+du)*.5f,b=(v+dv)*.5f;
        float x=axis==0?depth:axis==1?b:a;
        float y=axis==0?a:axis==1?depth:b;
        float z=axis==0?b:axis==1?a:depth;
        float s=(u%8+du)*8+(du==0?.01f:-.01f);
        float t=(v%8+dv)*8+(dv==0?.01f:-.01f);
        return new Point(x-N*.25f,y,z-N*.25f,(tile%4*64+(axis==0?t:s))/256,
                (tile/4*64+64-(axis==0?s:t))/256);
    }
}
