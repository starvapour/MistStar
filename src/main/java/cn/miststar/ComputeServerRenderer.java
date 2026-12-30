package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.Direction;

import static cn.miststar.ComputeRackModel.Part.*;
import static cn.miststar.ComputeRackModel.mesh;

// 机架按结构表逐格渲染，共用原位的方块光照和端口朝向。图鉴整机预览走同一套几何
final class ComputeServerRenderer {
    private ComputeServerRenderer() {}

    static void render(ComputeServer.Entity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var shape=e.shape;
        var pos=e.getBlockPos();
        int x=pos.getX()-e.origin.getX(),y=pos.getY()-e.origin.getY(),z=pos.getZ()-e.origin.getZ();
        if (shape==ComputeServer.Shape.SINGLE || x<0 || y<0 || z<0 || x>=shape.width || y>=shape.height || z>=shape.width)
            return;
        float time=e.getLevel()==null?0:e.getLevel().getGameTime()%3600+partial;
        int range=CompactRack.range(e);
        if (ModelPreferences.simpleMachines() || range>0) {
            CompactRack.cell(e.tier,shape,x,y,z,e.running(),range==2?0:time,pose,buffers,light,overlay);
            if (ComputeServer.usable(e.tier)) {
                pose.pushPose();
                MachineRenderer.orient(e,pose);
                CompactDraw.ports(e,pose,buffers,light,overlay);
                pose.popPose();
            }
            return;
        }
        var out=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        // 外缘跳线与弯头稍退到接口后方，阵列内部的连接面保持对齐
        float pad=1/96f;
        pose.pushPose();
        pose.translate(x==0?pad:0,0,z==0?pad:0);
        pose.scale(x==0 || x==shape.width-1?1-pad:1,y==shape.height-1?1-pad:1,
                z==0 || z==shape.width-1?1-pad:1);
        cell(e.tier,shape,x,y,z,e.running(),time,pose,out,light,overlay);
        pose.popPose();
        if (!ComputeServer.usable(e.tier)) return;
        var facing=e.getBlockState().getValue(Machines.FACING);
        for (int i=0;i<5;i++) if (MachinePortRenderer.mask(e,i)!=0)
            collar(e.tier,MachinePorts.side(facing,i),pose,out,light,overlay);
        if (e.tier==5) VeinEmission.server(e,pose,buffers,partial);
        pose.pushPose();
        MachineRenderer.orient(e,pose);
        MachinePortRenderer.render(e,pose,buffers,light,overlay);
        pose.popPose();
    }

    static void preview(int tier,ComputeServer.Shape shape,float ticks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (shape==ComputeServer.Shape.SINGLE) return;
        boolean simple=ModelPreferences.simpleMachines();
        var out=simple?null:ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        for (int x=0;x<shape.width;x++) for (int z=0;z<shape.width;z++) for (int y=0;y<shape.height;y++) {
            pose.pushPose();
            pose.translate(x,y,z);
            if (simple) CompactRack.cell(tier,shape,x,y,z,ComputeServer.usable(tier),ticks,pose,buffers,light,overlay);
            else cell(tier,shape,x,y,z,ComputeServer.usable(tier),ticks,pose,out,light,overlay);
            pose.popPose();
        }
    }

    static ComputeRackModel.Part component(ComputeServer.Shape shape,int x,int y,int z) {
        boolean compact=shape==ComputeServer.Shape.CLUSTER;
        return switch (shape.kind(x,y,z)) {
            case ComputeServer.KIND -> compact?CABINET:y==0?LOWER:UPPER;
            case ComputeServer.RACK -> PATCH;
            case ComputeServer.TRAY -> BRIDGE;
            case ComputeServer.HEAT -> CHILLER;
            default -> throw new IllegalStateException(shape.id);
        };
    }

    static void reverse(PoseStack pose) {
        pose.pushPose();
        pose.translate(1,0,1);
        pose.mulPose(Axis.YP.rotationDegrees(180));
    }

    private static void cell(int tier,ComputeServer.Shape shape,int x,int y,int z,boolean running,float ticks,
                             PoseStack pose,VertexConsumer out,int light,int overlay) {
        var part=component(shape,x,y,z);
        // 相对的两列机柜和顶架都将线束朝向中间的换热与配线列
        if (z==0) reverse(pose);
        int phase=((int)ticks+13*x+23*y+7*z)%40;
        boolean activity=running && phase!=0 && phase!=1 && phase!=15 && phase!=16 && phase!=17;
        mesh(tier,part).draw(pose.last(),out,light,overlay,activity);
        if (z==0) pose.popPose();
        if (part!=CHILLER) return;
        pose.pushPose();
        pose.translate(.5,12.25/16,.5);
        pose.mulPose(Axis.YP.rotationDegrees((running?ticks*(tier*3+1):0)+39*x));
        pose.translate(-.5,0,-.5);
        mesh(tier,ROTOR).draw(pose.last(),out,light,overlay,running);
        pose.popPose();
    }

    private static void collar(int tier,Direction side,PoseStack pose,VertexConsumer out,int light,int overlay) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        if (side==Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
        else if (side==Direction.DOWN) pose.mulPose(Axis.XP.rotationDegrees(90));
        else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
        // 套口比格面略低，彩色端盖位于 15.94/32 处，不能与格面或机架共面
        pose.scale(.992f,.992f,.987f);
        pose.translate(-.5,-.5,-.5);
        mesh(tier,COLLAR).draw(pose.last(),out,light,overlay,false);
        pose.popPose();
    }
}
