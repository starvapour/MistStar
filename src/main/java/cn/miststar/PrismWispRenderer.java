package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import cn.miststar.WanderingPrismWispGeometry.*;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class PrismWispRenderer extends EntityRenderer<PrismWisp> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(WanderingPrismWispGeometry.MATERIAL);
    private static final ResourceLocation GLOW=ResourceLocation.parse(WanderingPrismWispGeometry.OPTIONAL_DIM_MASK);

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PrismWisp.TYPE.get(),PrismWispRenderer::new);
    }

    private PrismWispRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(PrismWisp mob) { return SKIN; }

    @Override public void render(PrismWisp mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int period=WanderingPrismWispGeometry.LOOP_TICKS;
        int offset=mob.isAddedToLevel()?mob.getId()*37:0;
        double age=(Math.floorMod(mob.tickCount+offset,period)+partial)/20.;
        var mesh=WanderingPrismWispGeometry.atSeconds(age);
        int glow=145+(int)(43*Math.sin(age*Math.PI*.75)+24*Math.sin(age*Math.PI*2));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,.82,0);
        pose.scale(.22f,.22f,.22f);
        draw(mesh,pose.last(),buffers.getBuffer(RenderType.entityTranslucent(SKIN)),light,overlay,255);
        draw(mesh,pose.last(),buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)),LightTexture.FULL_BRIGHT,overlay,glow);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private static void draw(Mesh mesh,PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int alpha) {
        // 交付网格每对三角形按 ABC、ACD 排列，合为原版四边面并保留各角纹理坐标
        for (int i=0;i<mesh.triangles().size();i+=2) {
            var face=mesh.triangles().get(i);
            vertex(mesh,face.a(),pose,out,light,overlay,alpha);
            vertex(mesh,face.b(),pose,out,light,overlay,alpha);
            vertex(mesh,face.c(),pose,out,light,overlay,alpha);
            vertex(mesh,mesh.triangles().get(i+1).c(),pose,out,light,overlay,alpha);
        }
    }

    private static void vertex(Mesh mesh,Corner corner,PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int alpha) {
        var p=mesh.positions().get(corner.position());
        out.addVertex(pose.pose(),(float)p.x(),(float)p.y(),(float)p.z()).setColor(255,255,255,alpha)
                .setUv((float)corner.u(),(float)corner.v()).setOverlay(overlay).setLight(light).setNormal(pose,0,1,0);
    }
}
