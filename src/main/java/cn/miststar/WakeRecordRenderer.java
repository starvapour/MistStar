package cn.miststar;

import java.io.*;
import com.mojang.math.Axis;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class WakeRecordRenderer extends EntityRenderer<WakeRecord> {
    private static final ResourceLocation PALETTE=ResourceLocation.parse("miststar:textures/entity/"+WakeRecord.ID+".png");
    private static final WakeShape FIELD=load();
    WakeRecordRenderer(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(WakeRecord lens) {return PALETTE;}
    private static WakeShape load() {
        try(var stream=WakeRecordRenderer.class.getResourceAsStream("/assets/miststar/assembly/"+WakeRecord.ID+".json");
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            return new WakeShape(new Gson().fromJson(reader,float[][].class));
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose p,int light,int tint,WakeShape.P n,
                               WakeShape.P q,float u,float v) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z())
                .setColor(255,255,255,tint)
                .setUv(u/128,v/160).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    @Override public void render(WakeRecord e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(e.studying() || e.phase()<0?-yaw:-e.bearing()));
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(PALETTE));
        FIELD.draw(e.elapsed()+partial,e.phase()<0?-1:e.phase()+partial,e.point(),e.copied(),(glow,alpha,a,b,c,d,u,v,U,V)->{
            int value=LightTexture.pack(Math.max(LightTexture.block(light),glow),LightTexture.sky(light));
            var n=b.sub(a).cross(d.sub(a)).unit();
            vertex(out,p,value,alpha,n,a,(float)u,(float)V);
            vertex(out,p,value,alpha,n,b,(float)U,(float)V);
            vertex(out,p,value,alpha,n,c,(float)U,(float)v);
            vertex(out,p,value,alpha,n,d,(float)u,(float)v);
        });
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
