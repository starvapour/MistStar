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
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

final class MachinePortRenderer {
    // 红石专用端盖占图集第五格，和管夹使用的四个输送位互斥
    private static final int SIGNAL=1<<4;

    // 储电箱蓝进橙出。其余设备的绿口按机型固定为加工机收电或发电机送电。
    static int mask(BlockEntity machine,int index) {
        if (machine instanceof ResearchCore core) return index==1 && core.formed() && !core.tank()?2:0;
        int mode;
        if (machine instanceof GridPowerEntity grid) {
            mode=grid.shownPort(index);
            return channels(grid,mode);
        }
        if (machine instanceof MachineEntity e && e.tier>=2)
            mode=e.portOptions.withCompute(e.computePort).current(e.shownPort(index));
        else if (machine instanceof LogisticsDriver.Entity e && e.tier>=2) mode=e.sides[index];
        else if (machine instanceof PipeAssembler.Entity e && e.tier>=2 && e.tier<=5) mode=e.sides[index];
        else if (machine instanceof ComputeServer.Entity e && ComputeServer.usable(e.tier)
                && e.exterior(MachinePorts.side(e.getBlockState().getValue(Machines.FACING),index))) mode=e.side(index);
        else return 0;
        return channels(machine,mode);
    }

    static int channels(BlockEntity machine,int mode) {
        if (mode==MachinePortState.REDSTONE) return SIGNAL;
        if (machine instanceof GridPowerEntity grid) {
            if (!grid.generator) return mode;
            int material=switch (MachinePortState.gridBase(mode)) {
                case 1 -> 1;
                case 3 -> 2;
                default -> 0;
            };
            return material|(MachinePortState.gridPower(mode)?4:0)|(mode&MachinePortState.COMPUTE);
        }
        return MachinePortState.material(mode)|(MachinePortState.power(mode)?4:0)|(mode&MachinePortState.COMPUTE);
    }

    static int style(BlockEntity machine,int index) {
        int channels=mask(machine,index);
        return channels==0?-1:Integer.numberOfTrailingZeros(channels);
    }

    private static Quaternionf rotation(Direction side) {
        if (side==Direction.UP) return Axis.XP.rotationDegrees(-90);
        if (side==Direction.DOWN) return Axis.XP.rotationDegrees(90);
        return Axis.YP.rotationDegrees(-side.toYRot());
    }

    private static final class Turns {
        // 仅供本类的矩阵乘法读取，外部姿态栈使用独立的四元数
        static final Quaternionfc[] SIDES=new Quaternionfc[6];
        static {
            for (var side:Direction.values()) SIDES[side.ordinal()]=rotation(side);
        }
    }

    // 机器渲染器已转向实际操作面，这里只处理原稿朝南时的相对方向
    static void render(BlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        VertexConsumer out=null,socketBatch=null;
        BakedQuad[][] sockets=null;
        PoseStack.Pose frame=null;
        EntityFaces caps=null;
        for (int i=0;i<5;i++) {
            int channels=mask(machine,i);
            if (channels==0) continue;
            if (out==null) {
                // 这三种机身已内置贴板，不重复安装导套
                if (!(machine instanceof LogisticsDriver.Entity || machine instanceof PipeAssembler.Entity
                        || machine instanceof ComputeServer.Entity)) {
                    var id=BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
                    sockets=ConduitFittings.sockets(id);
                    if (sockets==null) return;
                }
                out=buffers.getBuffer(Sheets.solidBlockSheet());
                if (sockets!=null) socketBatch=ItemFaceBatch.forModel(out);
                if (pose.getClass()==PoseStack.class && ItemFaceBatch.supported(out)) {
                    frame=pose.last().copy();
                    caps=new EntityFaces(frame,out,light,overlay,-1);
                }
            }
            if (sockets!=null) ConduitFittings.draw(sockets[i],pose,socketBatch,light,overlay);
            var side=MachinePorts.side(machine,Direction.SOUTH,i);
            if (caps==null) {
                pose.pushPose();
                pose.translate(.5,.5,.5);
                pose.mulPose(rotation(side));
                frame=pose.last();
            } else {
                // 各面都从父姿态开始。平移与旋转不改变复制时保留的法线归一化标记。
                var parent=pose.last();
                var turn=Turns.SIDES[side.ordinal()];
                frame.pose().set(parent.pose()).translate(.5f,.5f,.5f).rotate(turn);
                frame.normal().set(parent.normal()).rotate(turn);
                caps.normal(0,0,1);
            }
            if (i==3 && machine instanceof MachineEntity e && e.id.equals("iron_alloy")) {
                // 轮缘转至格边，护圈中间留空
                plate(frame,caps,out,light,overlay,channels,-8,10,8,12,3,0,13,3);
                plate(frame,caps,out,light,overlay,channels,-12,-12,12,-10,0,13,16,16);
                plate(frame,caps,out,light,overlay,channels,-12,-10,-10,8,0,3,3,13);
                plate(frame,caps,out,light,overlay,channels,10,-10,12,8,13,3,16,13);
                plate(frame,caps,out,light,overlay,channels,-12,8,-8,12,3,3,13,13);
                plate(frame,caps,out,light,overlay,channels,8,8,12,12,3,3,13,13);
            } else plate(frame,caps,out,light,overlay,channels,-8,-8,8,8,0,0,16,16);
            if (caps==null) pose.popPose();
        }
    }

    private static void plate(PoseStack.Pose pose,EntityFaces caps,VertexConsumer out,int light,int overlay,int channels,
                              int left,int bottom,int right,int top,int u0,int v0,int u1,int v1) {
        // 同一块端盖按通道分区取贴图，各色边缘相接，无共面重叠
        int count=Integer.bitCount(channels),part=0;
        int half=right==8 && left==-8 && bottom==-8?8:12;
        for (int bits=channels;bits!=0;bits&=bits-1) {
            int a=Math.max(left,-half+2*half*part/count);
            int b=Math.min(right,-half+2*half*(++part)/count);
            if (b<=a) continue;
            float scale=(float)(u1-u0)/(right-left);
            segment(pose,caps,out,light,overlay,24+Integer.numberOfTrailingZeros(bits),a,bottom,b,top,
                    u0+(a-left)*scale,v0,u0+(b-left)*scale,v1);
        }
    }

    private static void segment(PoseStack.Pose pose,EntityFaces caps,VertexConsumer out,int light,int overlay,int tile,
                                int left,int bottom,int right,int top,float u0,int v0,float u1,int v1) {
        var sprite=ConduitFittings.atlas();
        int x=tile%8*16,y=tile/8*16;
        float minU=sprite.getU((x+u0+.05f)/128),maxU=sprite.getU((x+u1-.05f)/128);
        float minV=sprite.getV((y+v0+.05f)/128),maxV=sprite.getV((y+v1-.05f)/128);
        vertex(pose,caps,out,left,bottom,minU,maxV,light,overlay);
        vertex(pose,caps,out,right,bottom,maxU,maxV,light,overlay);
        vertex(pose,caps,out,right,top,maxU,minV,light,overlay);
        vertex(pose,caps,out,left,top,minU,minV,light,overlay);
    }

    private static void vertex(PoseStack.Pose pose,EntityFaces caps,VertexConsumer out,int x,int y,float u,float v,int light,int overlay) {
        // 端盖藏在套口内，避免贴着邻格边界的管道端面闪烁
        if (caps!=null) {
            caps.vertex(x/32f,y/32f,15.94f/32,u,v);
            return;
        }
        out.addVertex(pose,x/32f,y/32f,15.94f/32).setColor(-1).setUv(u,v).setOverlay(overlay)
                .setLight(light).setNormal(pose,0,0,1);
    }
}
