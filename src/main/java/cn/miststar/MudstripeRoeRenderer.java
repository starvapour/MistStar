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

final class MudstripeRoeRenderer extends EntityRenderer<MudstripeRoe> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/mudstripe_shore_roe.png");
    private static final Map<String,Face[]> RIG=load();
    MudstripeRoeRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(MudstripeRoe mob) { return SKIN; }

    private record Face(float[] data,Vector3f normal) {
        static Face create(float[] a) {
            Vector3f n=new Vector3f(a[5]-a[0],a[6]-a[1],a[7]-a[2])
                    .cross(a[10]-a[0],a[11]-a[1],a[12]-a[2]).normalize();
            return new Face(a,n);
        }
    }
    private static Map<String,Face[]> load() {
        var out=new HashMap<String,Face[]>();
        var path="/assets/miststar/assembly/mudstripe_shore_roe.json";
        try (var in=new InputStreamReader(MudstripeRoeRenderer.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            var g=new Gson();
            var obj=com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var entry:obj.entrySet()) {
                var faces=g.fromJson(entry.getValue(),float[][].class);
                out.put(entry.getKey(),Arrays.stream(faces).map(Face::create).toArray(Face[]::new));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return Map.copyOf(out);
    }
    private static void draw(PoseStack.Pose pose,VertexConsumer out,String part,int light) {
        for (var face:RIG.get(part)) {
            var a=face.data;
            var n=face.normal;
            for (int i=0;i<20;i+=5) out.addVertex(pose,a[i],a[i+1],a[i+2])
                    .setColor(255,255,255,255).setUv(a[i+3],a[i+4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
        }
    }
    private static final String[] CORE={"core0","core1","core2","core3"};
    private static final String[] FILM={"film0","film1","film2","film3"};
    private static final float[] ROOT={-.180375f,-.053625f,.063375f,.180375f};
    private static final float[] TOP={.43875f,.49725f,.49725f,.429f};
    @Override public void render(MudstripeRoe clutch,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        if (clutch.isInvisible()) return;
        float age=clutch.age()+partial;
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(-clutch.face().toYRot()));
        strands(p,buffers,light,age);
        p.popPose();
        super.render(clutch,yaw,partial,p,buffers,light);
    }
    static void strands(PoseStack p,MultiBufferSource buffers,int light,float age) {
        for (int layer=0;layer<2;layer++) {
            var out=buffers.getBuffer(layer==0?RenderType.entityCutoutNoCull(SKIN):RenderType.entityTranslucent(SKIN));
            var row=layer==0?CORE:FILM;
            for (int i=0;i<4;i++) {
                float f=Math.clamp((age-2*i)/(MudstripeRoe.SETTLE-6),0,1);
                float stretch=.44f+.56f*f*f*(3-2*f);
                p.pushPose();
                p.translate(ROOT[i]*(1-stretch),TOP[i]*(1-stretch),-.0625f*(1-stretch));
                p.scale(stretch,stretch,stretch);
                draw(p.last(),out,row[i],light);
                p.popPose();
            }
        }
    }
}
