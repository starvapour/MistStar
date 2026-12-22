package cn.miststar;

import cn.miststar.StarEnvoyShape.*;
import com.mojang.blaze3d.vertex.*;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class StarEnvoyRenderer extends EntityRenderer<StarEnvoy> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/tianyuan_star_envoy.png");
    private record Mesh(float[] body,float[] film) {}
    private final LinkedHashMap<Integer,Mesh> cache=new LinkedHashMap<>(32,.75f,true);
    StarEnvoyRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=.52f; }
    @Override public ResourceLocation getTextureLocation(StarEnvoy e){return SKIN;}
    private Mesh lookup(int phase,int beat) {
        int k=phase*12+beat;
        Mesh mesh=cache.get(k);
        if(mesh!=null)return mesh;
        Frame f=StarEnvoyShape.frame(phase,beat);
        mesh=new Mesh(pack(f.body()),pack(f.skin()));
        if(cache.size()>=24)cache.remove(cache.keySet().iterator().next());
        cache.put(k,mesh);
        return mesh;
    }
    private static float[] pack(java.util.List<Face> faces) {
        var data=new float[faces.size()*32];
        int index=0;
        for(var q:faces) {
            float u=(q.mat()%8*16+.05f)/128,v=(q.mat()/8*16+.05f)/64;
            float r=u+(q.w()-.1f)/128,b=v+(q.h()-.1f)/64;
            var normal=q.normal();
            for(int i=0;i<4;i++) {
                var p=switch(i){case 0->q.a();case 1->q.b();case 2->q.c();default->q.d();};
                data[index++]=(float)p.x()/16;
                data[index++]=(float)p.y()/16;
                data[index++]=(float)p.z()/16;
                data[index++]=i==1||i==2?r:u;
                data[index++]=i>=2?v:b;
                data[index++]=(float)normal.x();
                data[index++]=(float)normal.y();
                data[index++]=(float)normal.z();
            }
        }
        return data;
    }
    @Override public void render(StarEnvoy e,float yaw,float partial,PoseStack ps,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        Mesh mesh=lookup(e.state(),e.beat());
        ps.pushPose();
        float scale=e.getScale();
        ps.scale(scale,scale,scale);
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        draw(ps.last(),buffers.getBuffer(RenderType.entitySolid(SKIN)),mesh.body(),overlay,light);
        draw(ps.last(),buffers.getBuffer(RenderType.entityTranslucentCull(SKIN)),mesh.film(),overlay,light);
        ps.popPose();
        super.render(e,yaw,partial,ps,buffers,light);
    }
    private static void draw(PoseStack.Pose ps,VertexConsumer out,float[] data,int overlay,int light) {
        for(int i=0;i<data.length;i+=8) {
            out.addVertex(ps,data[i],data[i+1],data[i+2]).setColor(-1).setUv(data[i+3],data[i+4])
                    .setOverlay(overlay).setLight(light).setNormal(ps,data[i+5],data[i+6],data[i+7]);
        }
    }
}
