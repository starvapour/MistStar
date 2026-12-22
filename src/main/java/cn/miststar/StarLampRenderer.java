package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class StarLampRenderer implements BlockEntityRenderer<StarLamp.Projection> {
    private static RenderType sky(String name) {
        return RenderType.entityTranslucent(ResourceLocation.parse("miststar:textures/environment/"+name+".png"));
    }
    private static final RenderType EYE=sky("projected_eye"), STARS=sky("stars");
    @Override public int getViewDistance() { return 24; }
    @Override public void render(StarLamp.Projection lamp,float partial,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        var w=lamp.getLevel();
        if (w==null || !lamp.getBlockState().getValue(StarLamp.LIT) || !w.isEmptyBlock(lamp.getBlockPos().above())) return;
        float time=(w.getGameTime()%2400+partial)*Mth.TWO_PI/2400;
        stack.pushPose();
        stack.translate(.5,1.13+.04*Mth.sin(27*time),.5);
        stack.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        layer(stack,buffers,STARS,overlay,-.12f,.46f,.46f,5*time,158);
        layer(stack,buffers,EYE,overlay,0,.46f,.23f,.18f*Mth.sin(9*time),238);
        layer(stack,buffers,STARS,overlay,.13f,.33f,.33f,-9*time,140);
        stack.popPose();
    }
    private static void layer(PoseStack stack,MultiBufferSource buffers,RenderType type,int overlay,float z,float x,float y,float angle,int alpha) {
        var pose=stack.last();
        var draw=buffers.getBuffer(type);
        float cos=Mth.cos(angle),sin=Mth.sin(angle);
        for (int i=0;i<4;i++) {
            float u=i==1 || i==2?1:0,v=i<2?1:0;
            float dx=(2*u-1)*x,dy=(1-2*v)*y;
            draw.addVertex(pose,dx*cos-dy*sin,dx*sin+dy*cos,z).setColor(255,255,255,alpha)
                    .setUv(u,v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose,0,0,1);
        }
    }
}
