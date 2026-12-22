package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.QuasarGelShape.*;

final class QuasarGelRenderer extends EntityRenderer<QuasarGel> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/quasar_gel_folk.png");
    QuasarGelRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(QuasarGel h) { return TEX; }

    @Override public void render(QuasarGel h,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (h.isInvisible()) return;
        stack.pushPose();
        float scale=h.getScale();
        stack.scale(scale,scale,scale);
        stack.translate(0,QuasarGel.CENTER,0);
        stack.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,h.yBodyRotO,h.yBodyRot)));
        var pose=stack.last();
        int tick=h.tickCount+(h.isAddedToLevel()?h.getId()*13:0);
        int overlay=LivingEntityRenderer.getOverlayCoords(h,0);
        var sink=buffers.getBuffer(RenderType.entitySolid(TEX));
        boolean translucent=false;
        int index=0;
        for (Face f:body(tick/2)) {
            if (!translucent && f.part()==Part.MANTLE) {
                translucent=true;
                sink=buffers.getBuffer(RenderType.entityTranslucentCull(TEX));
            }
            int packed=translucent || f.part()==Part.DEVICE || h.hurtTime>0 ? light : LightTexture.FULL_BRIGHT;
            draw(pose,sink,f,tint(f,h.mode(),index++,tick),packed,overlay);
        }
        for (Face f:arm(h.extension(partial))) draw(pose,sink,f,f.argb(),light,overlay);
        stack.popPose();
        super.render(h,yaw,partial,stack,buffers,light);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer sink,Face f,int color,int packed,int overlay) {
        send(pose,sink,f,f.a(),color,packed,overlay);
        send(pose,sink,f,f.b(),color,packed,overlay);
        send(pose,sink,f,f.c(),color,packed,overlay);
        send(pose,sink,f,f.d(),color,packed,overlay);
    }
    private static void send(PoseStack.Pose pose,VertexConsumer sink,Face f,V p,int color,int packed,int overlay) {
        V n=f.normal();
        sink.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(color)
            .setUv(u(f,p),v(f,p)).setOverlay(overlay).setLight(packed).setNormal(pose,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
