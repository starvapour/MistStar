package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class HorizonFolkRenderer extends EntityRenderer<HorizonFolk> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/horizon_579.png");
    private record Mesh(float[] points,int[] colors) {}
    private static final LinkedHashMap<Integer,Mesh> CACHE=new LinkedHashMap<>(48,.75f,true);
    HorizonFolkRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(HorizonFolk mob) {return TEX;}
    private static Mesh lookup(int phase,int beat,boolean rift) {
        int key=(phase*8+beat)*2+(rift?1:0);
        var ready=CACHE.get(key);
        if (ready!=null) return ready;
        var faces=HorizonShape.frame(phase,beat,rift);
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
    private static int lightFor(int pigment,int light) {
        int floor=switch(pigment){case 0xffe9c4ff->9;case 0xffffefa2,0xfffff9dc->5;default->0;};
        return Math.max(light&65535,floor<<4)|(light&0xffff0000);
    }
    @Override public void render(HorizonFolk m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        stack.pushPose();
        float scale=m.getScale();
        stack.scale(scale,scale,scale);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(m.sector()*22.5f));
        var pose=stack.last();
        var sink=buffers.getBuffer(RenderType.entitySolid(TEX));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        var mesh=lookup(m.phase(),m.beat(),m.isAddedToLevel());
        var v=mesh.points;
        for(int i=0;i<v.length;i+=8) {
            sink.addVertex(pose,v[i],v[i+1],v[i+2]).setColor(mesh.colors[i/32]).setUv(v[i+3],v[i+4])
                .setOverlay(overlay).setLight(lightFor(mesh.colors[i/32],light)).setNormal(pose,v[i+5],v[i+6],v[i+7]);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
}
