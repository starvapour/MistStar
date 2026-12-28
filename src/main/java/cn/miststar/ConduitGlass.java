package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import static cn.miststar.Conduits.LINKS;
import static cn.miststar.Conduits.SIDES;

final class ConduitGlass {
    private static final float OUTER=7.75f,INNER=6.30f;
    private static final int OUTSIDE=0xffffffff,INSIDE=0xffbccfe0;
    private static Vertex[][] shapes;

    // 图集重载时按六面组合一次烘好。直管内外各四面，弯管仅在管芯与支臂交界处分段
    static void bake(TextureAtlasSprite sprite) {
        var baked=new Vertex[64][];
        for (int mask=0;mask<baked.length;mask++) {
            var corners=new ArrayList<Vertex>();
            for (var side:SIDES) {
                panels(corners,sprite,mask,side,OUTER);
                panels(corners,sprite,mask,side,INNER);
            }
            baked[mask]=corners.toArray(Vertex[]::new);
        }
        shapes=baked;
    }

    private static boolean linked(int mask,Direction d) {
        return (mask&(1<<d.ordinal()))!=0;
    }

    private static void panels(List<Vertex> out,TextureAtlasSprite sprite,int mask,Direction normal,float r) {
        boolean open=linked(mask,normal);
        Direction tangent=null;
        if (!open) {
            for (var d:SIDES) if (linked(mask,d) && d.getAxis()!=normal.getAxis()) {
                if (tangent!=null && tangent.getAxis()!=d.getAxis()) {
                    tangent=null;
                    break;
                }
                tangent=d;
            }
            if (tangent!=null) {
                panel(out,sprite,normal,tangent,r,linked(mask,tangent.getOpposite())?-16:-r,16,false);
                return;
            }
            var right=normal.getAxis()==Direction.Axis.X?Direction.SOUTH:Direction.EAST;
            panel(out,sprite,normal,right,r,-r,r,true);
        }
        // 开口方向不留横截面。两臂相交时，各自的外壁和内壁都恰好收至相应半径
        for (var d:SIDES) if (linked(mask,d) && d.getAxis()!=normal.getAxis())
            panel(out,sprite,normal,d,r,r,16,false);
    }

    private static void panel(List<Vertex> out,TextureAtlasSprite sprite,Direction n,Direction run,
                              float r,float start,float end,boolean center) {
        // 两端接头共享同一方向的压光，接入弯头时也保持上亮下暗
        if (n.getStepZ()*run.getStepX()-n.getStepX()*run.getStepZ()<0
                || run==Direction.DOWN || n.getAxis()==Direction.Axis.Y && run.getAxisDirection()==Direction.AxisDirection.NEGATIVE) {
            run=run.getOpposite();
            float previous=start;
            start=-end;
            end=-previous;
        }
        boolean inner=r==INNER;
        float u=inner?16:center?0:16+start;
        float v=inner || center?16:0;
        float width=inner || center?16:end-start;
        float u0=sprite.getU((u+.06f)/32),u1=sprite.getU((u+width-.06f)/32);
        float v0=sprite.getV((v+.06f)/32),v1=sprite.getV((v+15.94f)/32);
        float low=inner?r:-r;
        point(out,n,run,r,start,low,u0,inner?v0:v1);
        point(out,n,run,r,end,low,u1,inner?v0:v1);
        point(out,n,run,r,end,-low,u1,inner?v1:v0);
        point(out,n,run,r,start,-low,u0,inner?v1:v0);
    }

    private static void point(List<Vertex> out,Direction n,Direction run,float r,float dist,float side,float u,float v) {
        int nx=n.getStepX(),ny=n.getStepY(),nz=n.getStepZ();
        int dx=run.getStepX(),dy=run.getStepY(),dz=run.getStepZ();
        float x=16+r*nx+dist*dx+side*(ny*dz-nz*dy);
        float y=16+r*ny+dist*dy+side*(nz*dx-nx*dz);
        float z=16+r*nz+dist*dz+side*(nx*dy-ny*dx);
        out.add(new Vertex(x/32,y/32,z/32,u,v,r==INNER?n.getOpposite():n,r==INNER?INSIDE:OUTSIDE));
    }

    private record Vertex(float x,float y,float z,float u,float v,Direction normal,int color) {
        void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
            out.addVertex(pose,x,y,z).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light)
                    .setNormal(pose,normal.getStepX(),normal.getStepY(),normal.getStepZ());
        }
    }

    static void render(BlockState state,PoseStack.Pose pose,MultiBufferSource buffers,int light,int overlay) {
        if (shapes==null) return;
        int mask=0;
        for (int i=0;i<LINKS.length;i++) if (state.getValue(LINKS[i])) mask|=1<<i;
        var out=buffers.getBuffer(Sheets.translucentCullBlockSheet());
        for (var vertex:shapes[mask]) vertex.draw(pose,out,light,overlay);
    }
}
