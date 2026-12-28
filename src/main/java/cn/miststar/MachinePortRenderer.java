package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;

final class MachinePortRenderer {
    // 机壳只标识端口用途。自动收发由配置面板控制。
    static int style(BlockEntity machine,int index) {
        if (machine instanceof MachineEntity e) return e.tier>=2?e.sides[index]-1:-1;
        if (machine instanceof GridPowerEntity e) {
            return switch (e.sides[index]) {
                case 1 -> e.ambient?-1:e.generator?0:2;
                case 2 -> e.kind.equals("geothermal_generator")?3:2;
                default -> -1;
            };
        }
        return -1;
    }

    // 机器渲染器已转向实际操作面，这里只处理原稿朝南时的相对方向
    static void render(BlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        VertexConsumer out=null;
        BakedQuad[][] sockets=null;
        for (int i=0;i<5;i++) {
            int style=style(machine,i);
            if (style<0) continue;
            if (sockets==null) {
                var id=BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
                sockets=ConduitFittings.sockets(id);
                if (sockets==null) return;
                out=buffers.getBuffer(Sheets.solidBlockSheet());
            }
            ConduitFittings.draw(sockets[i],pose,out,light,overlay);
            pose.pushPose();
            pose.translate(.5,.5,.5);
            var side=MachinePorts.side(Direction.SOUTH,i);
            if (side==Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
            else if (side==Direction.DOWN) pose.mulPose(Axis.XP.rotationDegrees(90));
            else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            int tile=24+style;
            if (i==3 && machine instanceof MachineEntity e && e.id.equals("iron_alloy")) {
                // 轮缘转至格边，护圈中间留空
                plate(pose.last(),out,light,overlay,tile,-8,10,8,12,3,0,13,3);
                plate(pose.last(),out,light,overlay,tile,-12,-12,12,-10,0,13,16,16);
                plate(pose.last(),out,light,overlay,tile,-12,-10,-10,8,0,3,3,13);
                plate(pose.last(),out,light,overlay,tile,10,-10,12,8,13,3,16,13);
                plate(pose.last(),out,light,overlay,tile,-12,8,-8,12,3,3,13,13);
                plate(pose.last(),out,light,overlay,tile,8,8,12,12,3,3,13,13);
            } else plate(pose.last(),out,light,overlay,tile,-8,-8,8,8,0,0,16,16);
            pose.popPose();
        }
    }

    private static void plate(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int tile,
                              int left,int bottom,int right,int top,int u0,int v0,int u1,int v1) {
        var sprite=ConduitFittings.atlas();
        int x=tile%8*16,y=tile/8*16;
        float minU=sprite.getU((x+u0+.05f)/128),maxU=sprite.getU((x+u1-.05f)/128);
        float minV=sprite.getV((y+v0+.05f)/128),maxV=sprite.getV((y+v1-.05f)/128);
        vertex(pose,out,left,bottom,minU,maxV,light,overlay);
        vertex(pose,out,right,bottom,maxU,maxV,light,overlay);
        vertex(pose,out,right,top,maxU,minV,light,overlay);
        vertex(pose,out,left,top,minU,minV,light,overlay);
    }

    private static void vertex(PoseStack.Pose pose,VertexConsumer out,int x,int y,float u,float v,int light,int overlay) {
        // 端盖藏在套口内，避免贴着邻格边界的管道端面闪烁
        out.addVertex(pose,x/32f,y/32f,15.94f/32).setColor(-1).setUv(u,v).setOverlay(overlay)
                .setLight(light).setNormal(pose,0,0,1);
    }
}
