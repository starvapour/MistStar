package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CertificateWallRenderer implements BlockEntityRenderer<CertificateWall.Frame> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CertificateWall.TYPE.get(),ctx->new CertificateWallRenderer());
    }

    @Override public void render(CertificateWall.Frame frame,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var paper=frame.paper();
        if (paper.isEmpty()) return;
        var tag=CatchCertificate.data(paper);
        String id=tag.getString("Species");
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-frame.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot()));
        // 纸面宽 13 像素、高 9 像素，正面略高于纸张、低于木质外框。
        pose.translate(0,0,-7.22/16);
        pose.scale(1/192F,-1/192F,1/192F);
        text(pose,buffers,light,paper.getHoverName(),0,-44,140,1.32F,0xff774323);
        if (id.matches("[a-z0-9_]{1,64}")) {
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(Cocoon.id("textures/figurines_album/"+id+".png")));
            var p=pose.last();
            out.addVertex(p,-72,42,0).setColor(-1).setUv(0,.25F).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,-4,42,0).setColor(-1).setUv(.25F,.25F).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,-4,-26,0).setColor(-1).setUv(.25F,0).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,-72,-26,0).setColor(-1).setUv(0,0).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            text(pose,buffers,light,CatchCertificate.species(id),35,-25,70,1.17F,0xff174857);
            text(pose,buffers,light,CatchCertificate.weight(tag.getInt("Weight")),35,-10,70,1.08F,0xff6e3826);
            text(pose,buffers,light,Component.literal(tag.getString("Player")),35,4,70,1,0xff283643);
            text(pose,buffers,light,CatchCertificate.baitName(tag.getString("Bait")),35,18,70,1,0xff283643);
            text(pose,buffers,light,CatchCertificate.method(tag),35,32,70,1,0xff174857);
        }
        pose.popPose();
    }

    private static void text(PoseStack pose,MultiBufferSource buffers,int light,Component value,int x,int y,
                             int max,float size,int color) {
        var font=Minecraft.getInstance().font;
        int width=font.width(value);
        float scale=Math.min(size,(float)max/Math.max(1,width));
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale(scale,scale,scale);
        font.drawInBatch(value,-width*.5F,0,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,light);
        pose.popPose();
    }
}
