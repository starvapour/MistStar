package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

// 与机头共用四格指示窗。泵左侧为转子、右侧为叶轮，位置固定，不随空槽改变。
final class CompactFittings {
    private CompactFittings() {}

    static void draw(BlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        RunningParts parts=switch (machine) {
            case MachineEntity e -> e.parts;
            case GridPowerEntity e -> e.parts;
            default -> null;
        };
        if (parts==null || parts.getContainerSize()==0 || MachineDetail.range(machine.getBlockPos(),12,24)!=0) return;
        var out=buffers.getBuffer(Sheets.solidBlockSheet());
        if (parts.getContainerSize()==1) scale(pose.last(),out,12.5f,1,parts.visual("",0),light,overlay);
        else {
            scale(pose.last(),out,8,1,parts.visual("",0),light,overlay);
            scale(pose.last(),out,17,1,parts.visual("",1),light,overlay);
        }
    }

    // 工作灯图集的首尾各两像素为金属边。分别截取左部与右部，拼出四格而非完整七格。
    static void scale(PoseStack.Pose frame,VertexConsumer out,float x,float y,int installed,int light,int overlay) {
        var lamp=CompactModels.sprite("activity");
        if (lamp==null) return;
        int lit=Math.clamp(installed-1,0,4);
        float left=x/32,right=(x+7)/32,top=(y+4)/32,z=1+1/128f;
        int cut=2+Math.clamp(lit,1,3)*4;
        float split=left+(right-left)*cut/20;
        float a=lit>0?.625f:0,b=lit==4?.125f:0;
        CompactDraw.face(frame,out,lamp,Direction.SOUTH,left,y/32,z,split,top,z,
                0,a,cut/32f,a+.125f,lit>0?LightTexture.FULL_BRIGHT:light,overlay);
        CompactDraw.face(frame,out,lamp,Direction.SOUTH,split,y/32,z,right,top,z,
                (cut+12)/32f,b,1,b+.125f,lit==4?LightTexture.FULL_BRIGHT:light,overlay);
    }
}
