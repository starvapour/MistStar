package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

final class CompactDraw {
    private static final Direction[] FACES={Direction.SOUTH,Direction.EAST,Direction.NORTH,Direction.WEST,Direction.UP,Direction.DOWN};

    // 外贴标志离开机壳八分之一个原版像素，避免中距离深度取整使边线闪烁
    private static final float PANEL=.5f+1/128f;

    private CompactDraw() {}

    static void box(PoseStack pose,VertexConsumer out,String name,int light,int overlay,int mask) {
        var sprite=CompactModels.sprite(name);
        if (sprite==null) return;
        for (int i=0;i<FACES.length;i++) {
            var side=FACES[i];
            if ((mask & 1<<side.ordinal())==0) continue;
            float u=i%3/3f,v=i/3*.5f;
            face(pose.last(),out,sprite,side,0,0,0,1,1,1,u,v,u+1/3f,v+.5f,light,overlay);
        }
    }

    // 用贴图中朝外观察的左右和上下方向，顶面上缘朝北，底面上缘朝南
    static void face(PoseStack.Pose p,VertexConsumer out,TextureAtlasSprite sprite,Direction side,
                     float x,float y,float z,float X,float Y,float Z,float u0,float v0,float u1,float v1,
                     int light,int overlay) {
        float du=.05f/sprite.contents().width(),dv=.05f/sprite.contents().height();
        float left=sprite.getU(u0+du),right=sprite.getU(u1-du);
        float top=sprite.getV(v0+dv),bottom=sprite.getV(v1-dv);
        for (int i=0;i<4;i++) {
            boolean l=i==0 || i==3,b=i<2;
            float vx=switch (side) {
                case WEST -> x;
                case EAST -> X;
                case NORTH -> l?X:x;
                default -> l?x:X;
            };
            float vy=side==Direction.UP?Y:side==Direction.DOWN?y:b?y:Y;
            float vz=switch (side) {
                case SOUTH -> Z;
                case NORTH -> z;
                case EAST -> l?Z:z;
                case WEST -> l?z:Z;
                case UP -> b?Z:z;
                case DOWN -> b?z:Z;
            };
            out.addVertex(p,vx,vy,vz).setColor(-1).setUv(l?left:right,b?bottom:top)
                    .setOverlay(overlay).setLight(light).setNormal(p,side.getStepX(),side.getStepY(),side.getStepZ());
        }
    }

    static void ports(BlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        for (int i=0;i<5;i++) {
            int channels=MachinePortRenderer.mask(machine,i);
            if (channels!=0) port(pose,buffers,MachinePorts.side(Direction.SOUTH,i),channels,light,overlay);
        }
    }

    private static void orient(PoseStack pose,Direction side) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        if (side.getAxis().isVertical()) pose.mulPose(Axis.XP.rotationDegrees(side==Direction.UP?-90:90));
        else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
    }

    static void port(PoseStack pose,MultiBufferSource buffers,Direction side,int channels,int light,int overlay) {
        var sprite=CompactModels.sprite("ports");
        if (sprite==null || channels<=0) return;
        int tile=channels-1;
        float u=tile%4*.25f,v=tile/4*.25f;
        orient(pose,side);
        face(pose.last(),buffers.getBuffer(Sheets.cutoutBlockSheet()),sprite,Direction.SOUTH,
                -.3125f,-.3125f,PANEL,.3125f,.3125f,PANEL,u,v,u+.25f,v+.25f,light,overlay);
        pose.popPose();
    }

    // 指示窗在接口上方，停机用暗片，关闭动画后仍能从亮色读出实际工作状态
    static void activity(PoseStack pose,MultiBufferSource buffers,Direction side,int light,int overlay,
                         boolean active,float time) {
        var sprite=CompactModels.sprite("activity");
        if (sprite==null) return;
        int step=!active?0:ModelPreferences.animated()?1+(int)(time/3)%7:4;
        float v=step/8f;
        orient(pose,side);
        face(pose.last(),buffers.getBuffer(Sheets.solidBlockSheet()),sprite,Direction.SOUTH,
                -.21875f,.34375f,PANEL,.21875f,.46875f,PANEL,0,v,1,v+.125f,
                active?LightTexture.FULL_BRIGHT:light,overlay);
        pose.popPose();
    }
}
