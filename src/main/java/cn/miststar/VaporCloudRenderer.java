package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

// 以实际格的进度连续平移六面，横向相连的两列只绘制各自露出的高度
final class VaporCloudRenderer implements BlockEntityRenderer<VaporCloud.Flight> {
    private static final float EDGE=1f/9;
    private static final float EPS=.0005f;

    @Override public AABB getRenderBoundingBox(VaporCloud.Flight entity) {
        return new AABB(entity.getBlockPos()).expandTowards(0,1,0);
    }

    @Override public void render(VaporCloud.Flight flight,float partial,PoseStack stack,MultiBufferSource buffers,
                                 int light,int overlay) {
        var level=flight.getLevel();
        var pos=flight.getBlockPos();
        if (level==null || !(flight.getBlockState().getBlock() instanceof VaporCloud gas)) return;
        float lift=VaporCloud.lift(level,pos,partial);
        var below=pos.below();
        boolean joinDown=level.getBlockState(below).is(gas) && Math.abs(VaporCloud.lift(level,below,partial)-lift)<EPS;
        boolean joinUp=level.getBlockState(pos.above()).is(gas) && VaporCloud.lift(level,pos.above(),partial)<EPS;
        float bottom=lift+(joinDown?0:EDGE), top=lift+1;
        var out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var side=atlas.apply(Cocoon.id("block/vapor_side"));
        var end=atlas.apply(Cocoon.id("block/vapor_surface"));
        var shell=new Shell(stack.last(),out,light,overlay,MaterialPhases.color(gas.material),lift);
        if (!joinDown) shell.cap(end,bottom+EPS,false);
        if (!joinUp) shell.cap(end,top-EPS,true);
        for (var dir:Direction.Plane.HORIZONTAL)
            shell.flank(side,dir,level,pos.relative(dir),gas,bottom,top,partial);
    }

    private record Shell(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int rgb,float lift) {
        private void flank(TextureAtlasSprite sprite,Direction dir,Level world,BlockPos other,VaporCloud gas,
                           float lo,float hi,float partial) {
            // 相邻列可能早一步升起，检查上下各一格并裁去重叠部分
            if (VaporCloud.loaded(world,other)) {
                for (int y=-1;y<=1 && lo<hi-EPS;y++) {
                    var p=other.above(y);
                    var state=world.getBlockState(p);
                    if (!state.is(gas)) continue;
                    float d=VaporCloud.lift(world,p,partial);
                    float start=y+d;
                    if (d>EPS || state.getValue(VaporCloud.BOTTOM)) start+=EDGE;
                    if (start>lo+EPS) strip(sprite,dir,lo,Math.min(hi,start));
                    lo=Math.max(lo,y+d+1);
                }
            }
            if (hi>lo+EPS) strip(sprite,dir,lo,hi);
        }

        private void strip(TextureAtlasSprite sprite,Direction dir,float lo,float hi) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            float x=.5f+dx*(.5f-EPS),z=.5f+dz*(.5f-EPS);
            for (int i=0;i<4;i++) {
                boolean right=i==1 || i==2;
                float u=right?.5f:-.5f;
                float h=i<2?lo:hi;
                vertex(x+u*dz,h,z-u*dx,dx,0,dz,sprite,right?1:0,lift+1-h,1);
            }
        }

        private void cap(TextureAtlasSprite sprite,float h,boolean up) {
            for (int i=0;i<4;i++) {
                float x=i==1 || i==2?1:0;
                float z=(i>=2)^up?1:0;
                vertex(x,h,z,0,up?1:-1,0,sprite,x,z,up?1.08f:.85f);
            }
        }

        private void vertex(float x,float y,float z,int nx,int ny,int nz,TextureAtlasSprite sprite,float u,float v,float shade) {
            out.addVertex(pose,x,y,z).setColor(Math.min(255,(int)((rgb>>16&255)*shade)),
                    Math.min(255,(int)((rgb>>8&255)*shade)),Math.min(255,(int)((rgb&255)*shade)),255)
                    .setUv(sprite.getU(u),sprite.getV(v)).setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
        }
    }
}
