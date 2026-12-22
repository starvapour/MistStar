package cn.miststar;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class StasisDecomposerRenderer extends EntityRenderer<StasisDecomposer> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("miststar:textures/entity/stasis_decomposer_colony_dome.png");
    private static final List<float[]> FACES=load();
    private static List<float[]> load() {
        var faces=new ArrayList<float[]>();
        var stream=StasisDecomposerRenderer.class.getResourceAsStream("/assets/miststar/assembly/stasis_decomposer_colony_dome.json");
        try (var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            for (var raw:JsonParser.parseReader(reader).getAsJsonArray()) {
                var entry=raw.getAsJsonArray();
                var face=new float[21];
                for (int i=0;i<21;i++) face[i]=entry.get(i).getAsFloat();
                faces.add(face);
            }
        } catch(IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return List.copyOf(faces);
    }
    StasisDecomposerRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(StasisDecomposer h) { return TEXTURE; }
    @Override public void render(StasisDecomposer h,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (h.isInvisible()) return;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay=LivingEntityRenderer.getOverlayCoords(h,0);
        stack.pushPose();
        float scale=h.getScale();
        stack.scale(scale,scale,scale);
        var pose=stack.last();
        float stride=h.isAddedToLevel()?Math.min(1,h.walkAnimation.speed(partial)*3):h.previewStride();
        float phase=h.isAddedToLevel()?h.walkAnimation.position(partial)*1.52f:h.tickCount*.28f;
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-net.minecraft.util.Mth.rotLerp(partial,h.yBodyRotO,h.yBodyRot)));
        var shape=new StasisDecomposerShape(phase,stride,h.fold(partial),h.tickCount+partial);
        var verts=new float[12];
        var n=new Vector3f();
        var edge=new Vector3f();
        for (var q:FACES) {
            int g=(int)q[0];
            for (int k=0;k<4;k++) {
                int j=k*5+1;
                shape.vertex(g,q[j],q[j+1],q[j+2],verts,k*3);
            }
            n.set(verts[3]-verts[0],verts[4]-verts[1],verts[5]-verts[2]);
            edge.set(verts[9]-verts[0],verts[10]-verts[1],verts[11]-verts[2]);
            n.cross(edge);
            if (n.lengthSquared()<1e-14f) continue;
            n.normalize();
            for(int i=0;i<4;i++) {
                int k=i*3;
                out.addVertex(pose,verts[k],verts[k+1],verts[k+2]).setColor(-1)
                        .setUv(q[4+i*5]/128,q[5+i*5]/128).setOverlay(overlay).setLight(light).setNormal(pose,n.x,n.y,n.z);
            }
        }
        stack.popPose();
        super.render(h,yaw,partial,stack,buffers,light);
    }
}
