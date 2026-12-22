package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;

final class RefugeLinkRenderer extends EntityRenderer<RefugeLink> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/crowned_refuge_folk.png");
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:textures/entity/refuge_forest.png");
    // Each of the three archived photographs has its own pixel art lip. The plate faces its viewer.
    private static void archive(int frame,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        var sink=buffers.getBuffer(RenderType.entityCutoutNoCull(FOREST));
        var pose=stack.last();
        for(int i=0;i<4;i++) {
            boolean right=i==1 || i==2;
            float x=(float)(right?RefugeForest.RIGHT:RefugeForest.LEFT);
            float y=(float)(i<2?RefugeForest.BOTTOM:RefugeForest.TOP);
            float u=(192*(frame-1)+(right?191.5f:.5f))/576f;
            float v=(i<2?239.5f:.5f)/240f;
            sink.addVertex(pose,x,y,0).setColor(-1).setUv(u,v)
                    .setOverlay(overlay).setLight(light).setNormal(pose,0,0,1);
        }
    }
    private record Mesh(float[] points,int[] colors) {}
    private static final LinkedHashMap<Integer,Mesh> CACHE=new LinkedHashMap<>(48,.75f,true);
    RefugeLinkRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(RefugeLink mob) {return TEX;}
    private static Mesh lookup(int frame,int mode,int weight) {
        int key=(frame*5+mode)*9+weight;
        var ready=CACHE.get(key);
        if (ready!=null) return ready;
        var faces=RefugeLinkShape.pose(frame,mode,weight);
        var vertices=new float[faces.size()*4*8];
        var colors=new int[faces.size()];
        int n=0,index=0;
        for(var face:faces) {
            colors[index++]=face.argb();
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
        var mesh=new Mesh(vertices,colors);
        if (CACHE.size()>=48) CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(key,mesh);
        return mesh;
    }
    @Override public void render(RefugeLink m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        stack.pushPose();
        float scale=m.getScale();
        stack.scale(scale,scale,scale);
        if (!m.studying()) {
            var eye=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            stack.mulPose(Axis.YP.rotation((float)Math.atan2(eye.x-m.getX(),eye.z-m.getZ())));
        }
        // Light from the distant evening belongs to the far side of this aperture only.
        light=LightTexture.pack(Math.max(10,LightTexture.block(light)),LightTexture.sky(light));
        int frame=m.archive(Minecraft.getInstance().player);
        if (!m.studying() && frame!=RefugeForest.OFF) {
            archive(frame,stack,buffers,light,LivingEntityRenderer.getOverlayCoords(m,0));
            stack.popPose();
            super.render(m,yaw,partial,stack,buffers,light);
            return;
        }
        var pose=stack.last();
        var sink=buffers.getBuffer(RenderType.entitySolid(TEX));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        var mesh=lookup(m.frame(),m.poseIndex(),m.weight());
        var v=mesh.points;
        for(int i=0;i<v.length;i+=8) {
            sink.addVertex(pose,v[i],v[i+1],v[i+2]).setColor(mesh.colors[i/32]).setUv(v[i+3],v[i+4])
                .setOverlay(overlay).setLight(light).setNormal(pose,v[i+5],v[i+6],v[i+7]);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
}
