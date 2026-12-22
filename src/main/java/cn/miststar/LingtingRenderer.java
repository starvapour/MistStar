package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class LingtingRenderer extends EntityRenderer<Lingting> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/lingting.png");
    private static final Map<String,Face[]> RIG=load();
    LingtingRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(Lingting mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/lingting.json";
        try (var in=new InputStreamReader(LingtingRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var entry:obj.entrySet()) {
                var faces=g.fromJson(entry.getValue(),float[][].class);
                out.put(entry.getKey(),Arrays.stream(faces).map(Face::create).toArray(Face[]::new));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return Map.copyOf(out);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,String part,int light,int alpha) {
        for (var face:RIG.get(part)) {
            var a=face.data;
            var n=face.normal;
            for (int i=0;i<20;i+=5) out.addVertex(pose,a[i],a[i+1],a[i+2])
                    .setColor(255,255,255,alpha).setUv(a[i+3],a[i+4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    private static final String[] DUST={"dust0","dust1","dust2","dust3","dust4","dust5","dust6","dust7"};
    private static final String[] REPLY={"reply0","reply1","reply2"};
    @Override public void render(Lingting m,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        float time=m.tickCount+partial;
        float f=m.focus(partial),gone=m.fade(partial);
        float scatter=1-f+.35f*gone;
        float unit=m.getScale()/16;
        int mist=LightTexture.pack(Math.max(9,LightTexture.block(light)),LightTexture.sky(light));
        int glint=LightTexture.pack(Math.max(12,LightTexture.block(light)),LightTexture.sky(light));
        var out=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.scale(unit,unit,unit);
        p.translate(0,15,0);
        draw(p.last(),out,"veil",mist,Math.round(255*(.75f+.25f*f)*(1-gone)));
        for (int i=0;i<DUST.length;i++) {
            double phase=time*.047+i*.78539816;
            p.pushPose();
            p.translate(Math.cos(phase)*(1.37*scatter+.17),
                    Math.sin(phase*1.56)*(.68*scatter+.17),Math.sin(phase)*(1.27*scatter+.2));
            p.mulPose(Axis.YP.rotationDegrees((float)(scatter*18*Math.sin(phase+.2))));
            int alpha=(int)Math.round(255*(.62+.19*Math.sin(phase)+.17*f)*(1-gone));
            draw(p.last(),out,DUST[i],mist,alpha);
            p.popPose();
        }
        if (f>0) for (int i=0;i<REPLY.length;i++) {
            p.pushPose();
            p.mulPose(Axis.YP.rotationDegrees(time*4+i*120));
            draw(p.last(),out,REPLY[i],glint,Math.round(255*f*(1-gone)));
            p.popPose();
        }
        p.popPose();
        super.render(m,yaw,partial,p,buffers,light);
    }
}
