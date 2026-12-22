package cn.miststar.client.model;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.client.model.QuartzEdgeButterflyGeometry.*;

public final class QuartzEdgeButterflyModel {
    private QuartzEdgeButterflyModel() {}
    public static final ResourceLocation TEXTURE=ResourceLocation.parse("miststar:textures/entity/quartz_edge_butterfly.png");
    private static final ResourceLocation SEED=ResourceLocation.parse("miststar:textures/entity/quartz_edge_butterfly_seed.png");
    public static void render(PoseStack stack,MultiBufferSource buffers,int light,int overlay,double ticks,float span,boolean laying) {
        stack.pushPose();
        float size=span/18.70f;
        stack.scale(size,size,size);
        var pose=stack.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        draw(ticks,laying,(face,a,b,c,d,n,tint)->{
            float x=(u(face.tile())+.02f)/ATLAS,y=(v(face.tile())+.02f)/ATLAS,w=(TILE-2.04f)/ATLAS;
            vertex(pose,out,light,overlay,a,n,tint,x,y);
            vertex(pose,out,light,overlay,b,n,tint,x+w,y);
            vertex(pose,out,light,overlay,c,n,tint,x+w,y+w);
            vertex(pose,out,light,overlay,d,n,tint,x,y+w);
        });
        stack.popPose();
    }
    private static void vertex(PoseStack.Pose pose,VertexConsumer b,int light,int overlay,Point p,Point n,int colour,float u,float v){
        b.addVertex(pose,(float)p.x(),(float)p.y(),(float)p.z()).setColor(colour).setUv(u,v)
            .setOverlay(overlay).setLight(light).setNormal(pose,(float)n.x(),(float)n.y(),(float)n.z());
    }
    private static final class Egg {
        static final List<float[]> FACES=load();
        private static List<float[]> load(){
            var out=new ArrayList<float[]>();
            var path="/assets/miststar/assembly/quartz_edge_butterfly_seed.json";
            try (var reader=new InputStreamReader(QuartzEdgeButterflyModel.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
                for (var entry:JsonParser.parseReader(reader).getAsJsonArray()) {
                    var values=entry.getAsJsonArray();
                    var q=new float[23];
                    for(int i=0;i<23;i++) q[i]=values.get(i).getAsFloat();
                    out.add(q);
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
            return List.copyOf(out);
        }
    }
    public static final float SEED_HEIGHT=.077f;
    public static void egg(PoseStack.Pose p,MultiBufferSource buffers,int light,int overlay,boolean only){
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SEED));
        float k=SEED_HEIGHT/23;
        for(var q:Egg.FACES) for(int i=3;i<23;i+=5) {
            float x=q[i]*k,y=q[i+1]*k-(only?SEED_HEIGHT*.5f:SEED_HEIGHT+.004f);
            float z=q[i+2]*k+(only?0:.055f);
            out.addVertex(p,x,y,z).setColor(-1).setUv(q[i+3]/128,q[i+4]/128)
                .setOverlay(overlay).setLight(light).setNormal(p,q[0],q[1],q[2]);
        }
    }
}
