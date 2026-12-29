package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static cn.miststar.StorageModel.*;

// 按实际方块划分照明单元。消去内部面后，只合并同材质、同平面且不会跨出本格 UV 的矩形。
final class StorageMesh {
    static final class Tile {
        final int x,y,z;
        final Quad[] solid,glass;
        int light;
        private Tile(int x,int y,int z,Quad[] solid,Quad[] glass) {
            this.x=x;
            this.y=y;
            this.z=z;
            this.solid=solid;
            this.glass=glass;
        }

        boolean window() { return glass.length!=0; }
    }

    final Tile[] tiles;
    final int tier,height;
    final boolean transparent,continuousGlass;
    private static final int WINDOW=38;
    private final int panes;
    private int sky,block;

    StorageMesh(StorageModel model) {
        this.tier=model.tier;
        this.height=model.y;
        continuousGlass=model.kind==Storage.Kind.GAS || model.kind==Storage.Kind.LIQUID;
        var allocator=new Baker();
        var result=new ArrayList<Tile>();
        int windows=0;
        for (int y=0;y<model.y;y+=16) for (int z=0;z<model.z;z+=16) for (int x=0;x<model.x;x+=16) {
            var tile=allocator.bake(model,x,y,z,continuousGlass);
            if (tile!=null) {
                result.add(tile);
                if (tile.window()) windows++;
            }
        }
        tiles=result.toArray(Tile[]::new);
        panes=windows;
        transparent=panes!=0;
    }

    void light(Tile tile,int value) {
        if (tile.light==value) return;
        if (tile.window()) {
            sky+=LightTexture.sky(value)-LightTexture.sky(tile.light);
            block+=LightTexture.block(value)-LightTexture.block(tile.light);
        }
        tile.light=value;
    }

    // 介质沿整座罐连续着色，光照取观察窗外侧的均值，避免内部代表单元遮光发黑。
    int mediumLight(int fallback,int emission) {
        int direct=panes==0?LightTexture.block(fallback):(block+panes/2)/panes;
        int ambient=panes==0?LightTexture.sky(fallback):(sky+panes/2)/panes;
        return LightTexture.pack(Math.max(emission,direct),ambient);
    }

    private static final class Baker {
        private static final Quad[] EMPTY={};
        private final byte[] marks=new byte[6*4096];
        private final int[] rows=new int[6*256];
        private final ArrayList<Quad> solid=new ArrayList<>(),glass=new ArrayList<>();

        private void mark(int side,int plane,int u,int v,byte m,byte neighbor) {
            if (neighbor!=0 && (neighbor!=GLASS || m==GLASS)) return;
            int row=(side<<8)+(plane<<4)+v;
            marks[(row<<4)+u]=m;
            rows[row]|=1<<u;
        }

        private Tile bake(StorageModel model,int x,int y,int z,boolean tank) {
            int sx=model.x,sy=sx*model.z;
            byte[] vox=model.voxels;
            for (int j=0;j<16;j++) for (int k=0;k<16;k++) {
                int offset=(y+j)*sy+(z+k)*sx+x;
                for (int i=0;i<16;i++) {
                    int p=offset+i;
                    byte m=vox[p];
                    if (m==0 || m==SOCKET) continue;
                    mark(0,i,j,k,m,x+i==0?0:vox[p-1]);
                    mark(1,i,j,k,m,x+i==sx-1?0:vox[p+1]);
                    mark(2,j,k,i,m,y+j==0?0:vox[p-sy]);
                    mark(3,j,k,i,m,y+j==model.y-1?0:vox[p+sy]);
                    mark(4,k,i,j,m,z+k==0?0:vox[p-sx]);
                    mark(5,k,i,j,m,z+k==model.z-1?0:vox[p+sx]);
                }
            }
            for (int row=0;row<rows.length;row++) while (rows[row]!=0) {
                int u=Integer.numberOfTrailingZeros(rows[row]),v=row&15,p=row*16+u;
                byte mat=marks[p];
                int n=1;
                while (u+n<16 && (rows[row]&(1<<(u+n)))!=0 && marks[p+n]==mat) n++;
                int mask=((1<<n)-1)<<u;
                int h=1;
                next:while (v+h<16 && (rows[row+h]&mask)==mask) {
                    for (int i=0;i<n;i++) if (marks[p+h*16+i]!=mat) break next;
                    h++;
                }
                for (int i=0;i<h;i++) rows[row+i]&=~mask;
                int side=row>>8;
                int plane=((row>>4)&15)+(side&1);
                int a=x+(side<2?plane:side<4?v:u);
                int b=y+(side<2?u:side<4?plane:v);
                int c=z+(side<2?v:side<4?u:plane);
                var target=mat==GLASS?glass:solid;
                if (mat==GLASS && tank) {
                    // 同一窗面所有分片使用相同的模型坐标，绕过端口和框架时也不重置反光。
                    int s=side<4?c-model.z/2:a-model.x/2;
                    int t=side==2 || side==3?a-model.x/2:b-model.y/2;
                    target.add(new Quad(side,WINDOW,a,b,c,n,h,128+s,128+t));
                } else target.add(new Quad(side,mat,a,b,c,n,h,u,v));
            }
            if (solid.isEmpty() && glass.isEmpty()) return null;
            var tile=new Tile(x/16,y/16,z/16,solid.isEmpty()?EMPTY:solid.toArray(Quad[]::new),
                    glass.isEmpty()?EMPTY:glass.toArray(Quad[]::new));
            solid.clear();
            glass.clear();
            return tile;
        }
    }

    private static final Direction[] FACES={Direction.WEST,Direction.EAST,Direction.DOWN,Direction.UP,Direction.NORTH,Direction.SOUTH};
    private record Quad(int side,int mat,int x,int y,int z,int w,int h,int u,int v) {
        boolean hidden(Vec3 eye) {
            return switch (side) {
                case 0 -> eye.x>x+.003;
                case 1 -> eye.x<x-.003;
                case 2 -> eye.y>y+.003;
                case 3 -> eye.y<y-.003;
                case 4 -> eye.z>z+.003;
                default -> eye.z<z-.003;
            };
        }

        void emit(PoseStack.Pose pose,VertexConsumer out,StorageMesh mesh,int light,int overlay,
                  float amount,int tint,boolean overflow) {
            int material=mat;
            if (mat==VOLT || mat==BIN) {
                // 电量灯和仓格的存量标记自下而上点亮，数量只由服务器显示字段推导。
                boolean illuminated=amount>0 && (y<=19 || y-16<amount*(mesh.height-32));
                material=!illuminated?BASE:mat==BIN?EDGE:((y/4)&1)==0?GREEN:CYAN;
            } else if (mat==PANEL || mat==METER) {
                // 条形计量表在当前四边形内切分，不在空槽上叠同平面的色片。
                if ((mat==PANEL && (side<2 || side>=4) && Math.max(w,h)>=8)
                        || (mat==METER && (side==5 || side==1))) {
                    boolean alongU=mat==PANEL?side>=4:side==1;
                    boolean reverse=mat==PANEL && (side==4 || side==1);
                    float extent=alongU?w:h;
                    float edge=mat==PANEL?amount*extent:17+(mesh.height-34)*amount-y;
                    float filled=Math.clamp(edge,0,extent);
                    if (filled>0) {
                        int color=mat==PANEL?-1:tint;
                        int lamp=overflow?STOP:mat==PANEL?GREEN:BRIGHT;
                        rect(pose,out,mesh.tier,lamp,light,overlay,color,
                                reverse && alongU?w-filled:0,reverse && !alongU?h-filled:0,
                                !reverse && alongU?filled:w,!reverse && !alongU?filled:h);
                    }
                    if (filled<extent) rect(pose,out,mesh.tier,DARK,light,overlay,-1,
                            !reverse && alongU?filled:0,!reverse && !alongU?filled:0,
                            reverse && alongU?w-filled:w,reverse && !alongU?h-filled:h);
                    return;
                }
                material=BASE;
            }
            rect(pose,out,mesh.tier,material,light,overlay,-1,0,0,w,h);
        }

        private void rect(PoseStack.Pose pose,VertexConsumer out,int tier,int material,int light,int overlay,
                          int color,float left,float bottom,float right,float top) {
            if (tier<2 || tier==6) {
                if (material==LAMP || material==BRIGHT || material==IN || material==OUT) material=MID;
            } else if (material==LAMP || material==GREEN || material==CYAN || material==STOP ||
                    material==BRIGHT || material==IN || material==OUT) light=LightTexture.FULL_BRIGHT;
            int tile=material<=8?tier*16+(material-1):112+material-9;
            int texU=(tile&15)*16,texV=(tile>>4)*16;
            var dir=FACES[side];
            vertex(pose,out,dir,left,bottom,texU,texV,color,light,overlay);
            boolean positive=(side&1)!=0;
            vertex(pose,out,dir,positive?right:left,positive?bottom:top,texU,texV,color,light,overlay);
            vertex(pose,out,dir,right,top,texU,texV,color,light,overlay);
            vertex(pose,out,dir,positive?left:right,positive?top:bottom,texU,texV,color,light,overlay);
        }

        private void vertex(PoseStack.Pose pose,VertexConsumer out,Direction dir,float a,float b,
                            int texU,int texV,int color,int light,int overlay) {
            float dx=side<2?0:side<4?b:a,dy=side<2?a:side<4?0:b,dz=side<2?b:side<4?a:0;
            float us=side<2?v+b:u+a,vs=side<2?u+a:v+b;
            float tx=mat==WINDOW?us:texU+.12f+us*.985f;
            float ty=mat==WINDOW?256-vs:texV+15.88f-vs*.985f;
            out.addVertex(pose,(x+dx)/16,(y+dy)/16,(z+dz)/16).setColor(color)
                    .setUv(tx/256,ty/256)
                    .setOverlay(overlay).setLight(light).setNormal(pose,dir.getStepX(),dir.getStepY(),dir.getStepZ());
        }
    }

    void draw(PoseStack.Pose pose,VertexConsumer out,Vec3 eye,int light,int overlay,boolean glass,float fill,
              int tint,boolean overflow) {
        for (var tile:tiles) {
            var faces=glass?tile.glass:tile.solid;
            int local=light<0?tile.light:light;
            for (var quad:faces) if (eye==null || !quad.hidden(eye))
                quad.emit(pose,out,this,local,overlay,fill,tint,overflow);
        }
    }
}
