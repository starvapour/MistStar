package cn.miststar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class LightExcavatorRenderer extends EntityRenderer<LightExcavator> {
    private static final ResourceLocation ATLAS=ResourceLocation.parse("miststar:textures/entity/light_excavator.png");
    private static final float[][] CELLS=readCells();
    LightExcavatorRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=1.76f;}
    @Override public ResourceLocation getTextureLocation(LightExcavator e){return ATLAS;}
    private static float[][] readCells() {
        try(var stream=LightExcavatorRenderer.class.getResourceAsStream("/assets/miststar/assembly/light_excavator.json");
            var json=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            return new Gson().fromJson(json,float[][].class);
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose p,int light,int alpha,ExcavatorShape.P n,
                               ExcavatorShape.P q,double u,double v) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z()).setColor(255,255,255,alpha)
                .setUv((float)u/256,(float)v/128).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    @Override public void render(LightExcavator e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(e.study() || e.mode()==0?-yaw:-e.heading()));
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        double stride=e.study()?0:Math.min(1,e.walkAnimation.speed(partial)*4);
        double t=e.study()?Math.floorMod(e.tickCount,72)+partial:e.elapsed()+partial;
        ExcavatorShape.emit(CELLS,e.mode(),t,e.tickCount+partial,stride,new ExcavatorShape.Sink() {
            private VertexConsumer out;
            private boolean translucent;
            @Override public void face(int minimum,int alpha,ExcavatorShape.P a,ExcavatorShape.P b,ExcavatorShape.P c,
                                      ExcavatorShape.P d,double u,double v,double U,double V) {
                if(out==null || translucent!=(alpha<255)) {
                    translucent=alpha<255;
                    out=buffers.getBuffer(translucent?RenderType.entityTranslucent(ATLAS):RenderType.entityCutoutNoCull(ATLAS));
                }
                int value=LightTexture.pack(Math.max(LightTexture.block(light),minimum),LightTexture.sky(light));
                var n=b.sub(a).cross(d.sub(a)).unit();
                vertex(out,p,value,alpha,n,a,u,V);
                vertex(out,p,value,alpha,n,b,U,V);
                vertex(out,p,value,alpha,n,c,U,v);
                vertex(out,p,value,alpha,n,d,u,v);
            }
        });
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
