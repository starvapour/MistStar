package cn.miststar;

import cn.miststar.StarElfShape.*;
import com.mojang.blaze3d.vertex.*;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class StarElfRenderer extends EntityRenderer<StarElf> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/star_elf.png");
    private record Mesh(float[] body,byte[] mats) {}
    private final LinkedHashMap<Integer,Mesh> cache=new LinkedHashMap<>(32,.75f,true);
    StarElfRenderer(EntityRendererProvider.Context ctx) { super(ctx);shadowRadius=.31f; }
    @Override public ResourceLocation getTextureLocation(StarElf e){return SKIN;}
    private Mesh lookup(int phase,int beat) {
        int k=phase*12+beat;
        Mesh mesh=cache.get(k);
        if(mesh!=null)return mesh;
        mesh=pack(StarElfShape.frame(phase,beat));
        if(cache.size()>=48)cache.remove(cache.keySet().iterator().next());
        cache.put(k,mesh);
        return mesh;
    }
    private static Mesh pack(java.util.List<Face> faces) {
        var data=new float[faces.size()*32];
        var mats=new byte[faces.size()];
        int index=0;
        for(var q:faces) {
            mats[index/32]=(byte)q.mat();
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
        return new Mesh(data,mats);
    }
    @Override public void render(StarElf e,float yaw,float partial,PoseStack ps,MultiBufferSource buffers,int light) {
        if(e.isInvisible())return;
        Mesh mesh=lookup(e.poseId(),e.beat(partial));
        ps.pushPose();
        float scale=e.getScale();
        ps.scale(scale,scale,scale);
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-net.minecraft.util.Mth.rotLerp(partial,e.yBodyRotO,e.yBodyRot)));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var pose=ps.last();
        var out=buffers.getBuffer(RenderType.entitySolid(SKIN));
        var data=mesh.body();
        int left=e.paint(false),right=e.paint(true);
        for(int i=0;i<data.length;i+=8) {
            int mat=mesh.mats()[i/32];
            int argb=mat==StarElfShape.PAINT_A?left:mat==StarElfShape.PAINT_B?right:-1;
            out.addVertex(pose,data[i],data[i+1],data[i+2]).setColor(argb|0xff000000).setUv(data[i+3],data[i+4])
                    .setOverlay(overlay).setLight(light).setNormal(pose,data[i+5],data[i+6],data[i+7]);
        }
        ps.popPose();
        super.render(e,yaw,partial,ps,buffers,light);
    }
}
