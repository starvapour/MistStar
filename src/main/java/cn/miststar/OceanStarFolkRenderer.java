package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class OceanStarFolkRenderer extends EntityRenderer<OceanStarFolk> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/ocean_star_folk.png");
    private record Mesh(float[] points,int[] colors) {}
    private static final LinkedHashMap<Integer,Mesh> CACHE=new LinkedHashMap<>(48,.75f,true);
    OceanStarFolkRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(OceanStarFolk mob) {return TEX;}
    private static Mesh lookup(int phase,int beat,boolean near) {
        int key=(phase*12+beat)*2+(near?1:0);
        var ready=CACHE.get(key);
        if (ready!=null) return ready;
        var faces=OceanStarShape.frame(phase,beat,near);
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
                vertices[n++]=(face.tile()%4)*.25f+(k==1||k==2?high:low);
                vertices[n++]=(face.tile()/4)*.25f+(k>=2?high:low);
                vertices[n++]=(float)normal.x();
                vertices[n++]=(float)normal.y();
                vertices[n++]=(float)normal.z();
            }
        }
        var mesh=new Mesh(vertices,colors);
        if (CACHE.size()>=72) CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(key,mesh);
        return mesh;
    }
    @Override public void render(OceanStarFolk m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        stack.pushPose();
        float scale=m.getScale();
        stack.scale(scale,scale,scale);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(m.sector()*11.25f));
        var pose=stack.last();
        var sink=buffers.getBuffer(RenderType.entitySolid(TEX));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        var mesh=lookup(m.phase(),m.beat(),m.isAddedToLevel());
        var v=mesh.points;
        for(int i=0;i<v.length;i+=8) {
            sink.addVertex(pose,v[i],v[i+1],v[i+2]).setColor(mesh.colors[i/32]).setUv(v[i+3],v[i+4])
                .setOverlay(overlay).setLight(light).setNormal(pose,v[i+5],v[i+6],v[i+7]);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
}
