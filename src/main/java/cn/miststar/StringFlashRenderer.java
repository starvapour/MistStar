package cn.miststar;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class StringFlashRenderer extends EntityRenderer<StringFlash> {
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/string_flash_swarm.png");
    private final Map<String,float[][]> mesh=new HashMap<>();
    StringFlashRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.46f;
        try(var stream=StringFlashRenderer.class.getResourceAsStream("/assets/miststar/assembly/string_flash_swarm.json")) {
            var data=JsonParser.parseString(new String(stream.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            var gson=new Gson();
            for(var e:data.entrySet())mesh.put(e.getKey(),gson.fromJson(e.getValue(),float[][].class));
        } catch(IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public ResourceLocation getTextureLocation(StringFlash e){return SKIN;}
    private void draw(PoseStack.Pose pose,VertexConsumer out,String name,int light,int alpha) {
        for(float[] q:mesh.get(name)) {
            for(int i=0;i<20;i+=5)out.addVertex(pose,q[i],q[i+1],q[i+2]).setColor(255,255,255,alpha)
                    .setUv(q[i+3],q[i+4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,q[20],q[21],q[22]);
        }
    }
    @Override public void render(StringFlash e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        int tick=e.tickCount,elapsed=e.phase(),window=StringFlashMotion.window(elapsed);
        int glimmer=LightTexture.pack(Math.max(LightTexture.block(light),11),LightTexture.sky(light));
        pose.pushPose();
        pose.scale(e.getScale(),e.getScale(),e.getScale());
        var opaque=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        if(e.individual()) {
            draw(pose.last(),opaque,"individual",light,255);
        } else {
            draw(pose.last(),opaque,"vessel",light,255);
            draw(pose.last(),opaque,"phase"+Math.min(2,window),light,255);
            for(int side:new int[]{-1,1}) {
                pose.pushPose();
                pose.translate(side*.453125,.5,0);
                pose.mulPose(Axis.XP.rotationDegrees(side*elapsed*2));
                draw(pose.last(),opaque,"iris",light,255);
                pose.popPose();
            }
            StringFlashMotion.frame(tick,elapsed,(name,x,y,z,k)->{
                pose.pushPose();
                pose.translate(x/16,y/16,z/16);
                pose.scale((float)k,(float)k,(float)k);
                draw(pose.last(),opaque,name,"white".equals(name)||"line".equals(name)?glimmer:light,255);
                pose.popPose();
            });
            var translucent=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
            if(window==2)draw(pose.last(),translucent,"emissive",glimmer,145);
            draw(pose.last(),translucent,"glass",light,255);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
