package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class YixingRenderer extends EntityRenderer<Yixing> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/yixing_civilian_species.png");
    private record Mesh(float[] points,int[] colors,int solid) {}
    private static final LinkedHashMap<Integer,Mesh> CACHE=new LinkedHashMap<>(80,.75f,true);
    YixingRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=.38f; }
    @Override public ResourceLocation getTextureLocation(Yixing mob) {return TEX;}
    private static Mesh lookup(int frame,int mode,int weight) {
        int key=(frame*5+mode)*9+weight;
        var ready=CACHE.get(key);
        if (ready!=null) return ready;
        var faces=YixingShape.pose(frame,mode,weight);
        var vertices=new float[faces.size()*4*8];
        var colors=new int[faces.size()];
        int n=0,index=0,solid=0;
        for(var face:faces) {
            colors[index++]=face.argb();
            if ((face.argb()>>>24)==255) solid+=32;
            var normal=face.normal();
            float low=.5f/16,high=(face.span()-.5f)/16;
            for(int k=0;k<4;k++){
                var v=switch(k){case 0->face.a();case 1->face.b();case 2->face.c();default->face.d();};
                vertices[n++]=(float)v.x()/16;
                vertices[n++]=(float)v.y()/16;
                vertices[n++]=(float)v.z()/16;
                vertices[n++]=k==1||k==2?high:low;
                vertices[n++]=k>=2?high:low;
                vertices[n++]=(float)normal.x();
                vertices[n++]=(float)normal.y();
                vertices[n++]=(float)normal.z();
            }
        }
        var mesh=new Mesh(vertices,colors,solid);
        if (CACHE.size()>=80) CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(key,mesh);
        return mesh;
    }
    @Override public void render(Yixing m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        stack.pushPose();
        float scale=m.getScale();
        stack.scale(scale,scale,scale);
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot)));
        var pose=stack.last();
        var sink=buffers.getBuffer(RenderType.entitySolid(TEX));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        var mesh=lookup(m.frame(partial),m.poseIndex(),m.weight());
        var v=mesh.points;
        for(int i=0;i<v.length;i+=8) {
            if (i==mesh.solid) sink=buffers.getBuffer(RenderType.entityTranslucentCull(TEX));
            sink.addVertex(pose,v[i],v[i+1],v[i+2]).setColor(mesh.colors[i/32]).setUv(v[i+3],v[i+4])
                .setOverlay(overlay).setLight(light).setNormal(pose,v[i+5],v[i+6],v[i+7]);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
}
