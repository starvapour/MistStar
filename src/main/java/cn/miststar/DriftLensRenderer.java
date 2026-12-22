package cn.miststar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class DriftLensRenderer extends EntityRenderer<DriftLens> {
    private static final ResourceLocation PALETTE=ResourceLocation.parse("miststar:textures/entity/"+DriftLens.ID+".png");
    private static final DriftOptics FIELD=load();
    DriftLensRenderer(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(DriftLens lens) {return PALETTE;}
    private static DriftOptics load() {
        try(var stream=DriftLensRenderer.class.getResourceAsStream("/assets/miststar/assembly/"+DriftLens.ID+".json");
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            return new DriftOptics(new Gson().fromJson(reader,float[][].class));
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose p,int light,int tint,DriftOptics.P n,
                               DriftOptics.P q,float u,float v) {
        out.addVertex(p,(float)q.x(),(float)q.y(),(float)q.z())
                .setColor(tint>>>24,(tint>>>16)&255,(tint>>>8)&255,tint&255)
                .setUv(u/16,v/16).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
    }
    @Override public void render(DriftLens e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        pose.pushPose();
        float scale=e.getScale();
        pose.scale(scale,scale,scale);
        var p=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(PALETTE));
        FIELD.draw(e.elapsed()+partial,e.frame(partial),e.copied(),(tile,glow,tint,a,b,c,d)->{
            int value=LightTexture.pack(Math.max(LightTexture.block(light),glow),LightTexture.sky(light));
            int cell=tile<0?15:tile;
            float u=4*(cell%4)+.5f,v=4*(cell/4)+.5f;
            var n=b.sub(a).cross(d.sub(a)).unit();
            vertex(out,p,value,tint,n,a,u,v+3);
            vertex(out,p,value,tint,n,b,u+3,v+3);
            vertex(out,p,value,tint,n,c,u+3,v);
            vertex(out,p,value,tint,n,d,u,v);
        });
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
