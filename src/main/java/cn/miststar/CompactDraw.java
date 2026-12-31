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
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class CompactDraw {
    private static final Direction[] FACES={Direction.SOUTH,Direction.EAST,Direction.NORTH,Direction.WEST,Direction.UP,Direction.DOWN};

    // 外贴标志离开机壳八分之一个原版像素，避免中距离深度取整使边线闪烁
    private static final float PANEL=.5f+1/128f;

    private static final Quaternionf[] TURNS=new Quaternionf[FACES.length];
    static {
        for (var side:FACES) TURNS[side.ordinal()]=turn(side);
    }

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
        face(p,out,sprite,side,x,y,z,X,Y,Z,u0,v0,u1,v1,light,overlay,-1);
    }

    static void face(PoseStack.Pose p,VertexConsumer out,TextureAtlasSprite sprite,Direction side,
                     float x,float y,float z,float X,float Y,float Z,float u0,float v0,float u1,float v1,
                     int light,int overlay,int argb) {
        float du=.05f/sprite.contents().width(),dv=.05f/sprite.contents().height();
        float left=sprite.getU(u0+du),right=sprite.getU(u1-du);
        float top=sprite.getV(v0+dv),bottom=sprite.getV(v1-dv);
        // 原生缓冲一次写齐属性。保留 Pose 对反射、非均匀缩放和自定义法线矩阵的处理
        Vector3f point=null;
        float nx=0,ny=0,nz=0;
        if (ItemFaceBatch.supported(out)) {
            point=p.transformNormal(side.getStepX(),side.getStepY(),side.getStepZ(),new Vector3f());
            nx=point.x;
            ny=point.y;
            nz=point.z;
        }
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
            float u=l?left:right,v=b?bottom:top;
            if (point==null) {
                out.addVertex(p,vx,vy,vz).setColor(argb).setUv(u,v)
                        .setOverlay(overlay).setLight(light).setNormal(p,side.getStepX(),side.getStepY(),side.getStepZ());
            } else {
                p.pose().transformPosition(vx,vy,vz,point);
                out.addVertex(point.x,point.y,point.z,argb,u,v,overlay,light,nx,ny,nz);
            }
        }
    }

    static void ports(BlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        boolean standard=pose.getClass()==PoseStack.class && buffers.getClass()==MultiBufferSource.BufferSource.class;
        var parent=standard?pose.last():null;
        boolean pushed=false;
        try {
            for (int i=0;i<5;i++) {
                int channels=MachinePortRenderer.mask(machine,i);
                if (channels==0) continue;
                var side=MachinePorts.side(machine,Direction.SOUTH,i);
                var sprite=CompactModels.sprite("ports");
                if (sprite==null) continue;
                if (!pushed) {
                    pose.pushPose();
                    pushed=true;
                } else {
                    // 上次仅平移和旋转，不改变法线归一化标志。每个方向均从原矩阵起算
                    var panel=pose.last();
                    panel.pose().set(parent.pose());
                    panel.normal().set(parent.normal());
                }
                var out=drawPort(pose,buffers,sprite,side,channels,light,overlay);
                if (!standard || !ItemFaceBatch.supported(out)) {
                    pose.popPose();
                    pushed=false;
                }
            }
        } finally {
            if (pushed) pose.popPose();
        }
    }

    private static Quaternionf turn(Direction side) {
        return side.getAxis().isVertical()?Axis.XP.rotationDegrees(side==Direction.UP?-90:90)
                :Axis.YP.rotationDegrees(-side.toYRot());
    }

    private static void orient(PoseStack pose,Direction side) {
        pose.translate(.5,.5,.5);
        pose.mulPose(pose.getClass()==PoseStack.class?TURNS[side.ordinal()]:turn(side));
    }

    static void port(PoseStack pose,MultiBufferSource buffers,Direction side,int channels,int light,int overlay) {
        var sprite=CompactModels.sprite("ports");
        if (sprite==null || channels<=0) return;
        pose.pushPose();
        try {
            drawPort(pose,buffers,sprite,side,channels,light,overlay);
        } finally {
            pose.popPose();
        }
    }

    private static VertexConsumer drawPort(PoseStack pose,MultiBufferSource buffers,TextureAtlasSprite sprite,
                                           Direction side,int channels,int light,int overlay) {
        int tile=channels-1;
        float u=tile%4*.25f,v=tile/4*.25f;
        orient(pose,side);
        var frame=pose.last();
        var out=buffers.getBuffer(Sheets.cutoutBlockSheet());
        face(frame,out,sprite,Direction.SOUTH,-.3125f,-.3125f,PANEL,.3125f,.3125f,PANEL,
                u,v,u+.25f,v+.25f,light,overlay);
        return out;
    }

    // 指示窗在接口上方，停机用暗片，关闭动画后仍能从亮色读出实际工作状态
    static void activity(PoseStack pose,MultiBufferSource buffers,Direction side,int light,int overlay,
                         boolean active,float time) {
        var sprite=CompactModels.sprite("activity");
        if (sprite==null) return;
        int step=!active?0:ModelPreferences.animated()?1+(int)(time/3)%7:4;
        float v=step/8f;
        pose.pushPose();
        try {
            orient(pose,side);
            face(pose.last(),buffers.getBuffer(Sheets.solidBlockSheet()),sprite,Direction.SOUTH,
                    -.21875f,.34375f,PANEL,.21875f,.46875f,PANEL,0,v,1,v+.125f,
                    active?LightTexture.FULL_BRIGHT:light,overlay);
        } finally {
            pose.popPose();
        }
    }
}
