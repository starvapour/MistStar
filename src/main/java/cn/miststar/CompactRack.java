package cn.miststar;

import cn.miststar.ComputeRackModel.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

final class CompactRack {
    private static final String[][] NAMES=new String[7][Part.values().length];
    static {
        for (int tier=0;tier<NAMES.length;tier++) for (var part:Part.values())
            NAMES[tier][part.ordinal()]="rack_"+tier+"_"+part.name().toLowerCase(Locale.ROOT);
    }

    private CompactRack() {}

    // 整座机组按同一外包盒切换，避免跨过距离分界时机架之间开缝
    static int range(ComputeServer.Entity e) {
        var p=e.origin;
        return MachineDetail.range(new AABB(p.getX(),p.getY(),p.getZ(),
                p.getX()+e.shape.width,p.getY()+e.shape.height,p.getZ()+e.shape.width));
    }

    private static int bit(Direction face) { return 1<<face.ordinal(); }

    static void cell(int tier,ComputeServer.Shape shape,int x,int y,int z,boolean running,float ticks,
                     PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        // 北列绕中心旋转半周，两排的外侧面在模型局部均为南面
        boolean north=z==0;
        int mask=0;
        if (north || z==shape.width-1) mask|=bit(Direction.SOUTH);
        if (x==0) mask|=bit(north?Direction.EAST:Direction.WEST);
        if (x==shape.width-1) mask|=bit(north?Direction.WEST:Direction.EAST);
        if (y==0) mask|=bit(Direction.DOWN);
        if (y==shape.height-1) mask|=bit(Direction.UP);
        if (mask==0) return;
        var part=ComputeServerRenderer.component(shape,x,y,z);
        if (north) ComputeServerRenderer.reverse(pose);
        CompactDraw.box(pose,buffers.getBuffer(Sheets.solidBlockSheet()),NAMES[tier][part.ordinal()],light,overlay,mask);
        if (ComputeServer.usable(tier)) {
            // 机柜在正面显示状态，配线架侧面与顶置换热器也能观察到机组负荷
            if ((mask&bit(Direction.SOUTH))!=0 && part!=Part.CHILLER && part!=Part.BRIDGE)
                CompactDraw.activity(pose,buffers,Direction.SOUTH,light,overlay,running,ticks);
            if (part==Part.PATCH && (x==0 || x==shape.width-1))
                CompactDraw.activity(pose,buffers,x==0?Direction.WEST:Direction.EAST,light,overlay,running,ticks);
            if (part==Part.CHILLER) CompactDraw.activity(pose,buffers,Direction.UP,light,overlay,running,ticks);
        }
        if (north) pose.popPose();
    }
}
