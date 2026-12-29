package cn.miststar;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;

// 下反应室是方柱。上层四角退台，围住十字形极靴，避开角部未占用的四格。
final class FusionGlass {
    private static final RenderType WINDOW=RenderType.create("miststar_sight_glass",
            DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,16384,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setCullState(RenderStateShard.NO_CULL)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    private static final float SIDE=36,ARM=15.5f,BOTTOM=50.5f,STEP=95,TOP=116.5f;
    private final PoseStack.Pose frame;
    private final VertexConsumer out;
    private final int tint;

    private FusionGlass(PoseStack pose,VertexConsumer out,int tint) {
        this.frame=pose.last();
        this.out=out;
        this.tint=tint;
    }

    static void draw(PoseStack pose,MultiBufferSource buffers,Direction face,boolean ice) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.scale(1/32f,1/32f,1/32f);
        pose.translate(-32,0,-64);
        var out=buffers.getBuffer(WINDOW);
        int tint=ice?0x4894d4ff:0x206ebfe0;
        var window=new FusionGlass(pose,out,tint);
        window.lid(-SIDE,-SIDE,SIDE,SIDE,BOTTOM);
        window.lid(-ARM,-ARM,ARM,ARM,TOP);
        for (int i=0;i<4;i++) {
            window.wall(-SIDE,BOTTOM,SIDE,STEP,SIDE);
            window.wall(-ARM,STEP,ARM,TOP,SIDE);
            window.wall(ARM,STEP,SIDE,TOP,ARM);
            window.wall(-SIDE,STEP,-ARM,TOP,ARM);
            window.lid(ARM,ARM,SIDE,SIDE,STEP);
            window.lid(-ARM,ARM,ARM,SIDE,TOP);
            // 细铟封条与低反射玻璃的高光固定在外壁，中央观察区保持清澈。
            window.panel(-SIDE,STEP-1,-ARM,STEP,SIDE,0xacb3f1ff);
            window.panel(ARM,STEP-1,SIDE,STEP,SIDE,0xacb3f1ff);
            window.panel(-SIDE+1,BOTTOM+1,SIDE-1,BOTTOM+2,SIDE,0x8db1edff);
            window.panel(-SIDE+1,BOTTOM+2,-SIDE+2,STEP-1,SIDE,0x9dc7f6ff);
            window.panel(SIDE-2,BOTTOM+2,SIDE-1,STEP-1,SIDE,0x9dc7f6ff);
            window.panel(-28,55,28,56,SIDE,0x6084dcff);
            window.panel(-ARM+1,TOP-1,ARM-1,TOP,SIDE,0x889ceaff);
            for (int j=0;j<5;j++) {
                int x=-30+2*j,y=78+2*j;
                window.panel(x,y,x+3,y+2,SIDE,0x8bdeffff);
                if (j<3) window.panel(x+8,y+1,x+10,y+3,SIDE,0x55bcfaff);
                window.panel(-x-3,y-17,-x-1,y-15,SIDE,0x63d0faff);
            }
            pose.mulPose(Axis.YP.rotationDegrees(90));
        }
        pose.popPose();
    }

    private void lid(float x,float z,float X,float Z,float y) {
        out.addVertex(frame,x,y,z).setColor(tint);
        out.addVertex(frame,X,y,z).setColor(tint);
        out.addVertex(frame,X,y,Z).setColor(tint);
        out.addVertex(frame,x,y,Z).setColor(tint);
    }

    private void wall(float x,float y,float X,float Y,float z) {
        panel(x,y,X,Y,z,tint);
        panel(x,Y-3,X,Y,z,0x248bdaff);
    }

    private void panel(float x,float y,float X,float Y,float z,int color) {
        out.addVertex(frame,x,y,z).setColor(color);
        out.addVertex(frame,X,y,z).setColor(color);
        out.addVertex(frame,X,Y,z).setColor(color);
        out.addVertex(frame,x,Y,z).setColor(color);
    }
}
