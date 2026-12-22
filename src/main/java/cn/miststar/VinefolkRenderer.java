package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class VinefolkRenderer extends EntityRenderer<Vinefolk> {
    private static final ResourceLocation TEX=ResourceLocation.parse("miststar:textures/entity/vinefolk.png");
    private static final LinkedHashMap<Integer,float[]> CACHE=new LinkedHashMap<>(128,.75f,true);
    VinefolkRenderer(EntityRendererProvider.Context ctx) {super(ctx);}
    @Override public ResourceLocation getTextureLocation(Vinefolk mob) {return TEX;}
    // 用有限帧的相同顶点缓存，避免每个观察者逐帧重新构造所有根足和枝叶
    private static float[] lookup(int frame,int mode,int weight) {
        int key=(frame*5+mode)*9+weight;
        var vertices=CACHE.get(key);
        if (vertices!=null) return vertices;
        var boxes=VinefolkShape.pose(frame,mode,weight);
        vertices=new float[boxes.size()*6*4*8];
        int n=0;
        for(var b:boxes) for(int f=0;f<6;f++) {
            var normal=b.normal(f);
            for(int k=0;k<4;k++){
                var v=b.point(f,k);
                vertices[n++]=(float)v.x()/16;
                vertices[n++]=(float)v.y()/16;
                vertices[n++]=(float)v.z()/16;
                vertices[n++]=VinefolkShape.u(b.material(),f,k);
                vertices[n++]=VinefolkShape.v(b.material(),f,k);
                vertices[n++]=(float)normal.x();
                vertices[n++]=(float)normal.y();
                vertices[n++]=(float)normal.z();
            }
        }
        if (CACHE.size()>=128) CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(key,vertices);
        return vertices;
    }
    @Override public void render(Vinefolk m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (m.isInvisible()) return;
        stack.pushPose();
        float scale=m.getScale();
        stack.scale(scale,scale,scale);
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot)));
        var pose=stack.last();
        var sink=buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        var v=lookup(m.frame(partial),m.poseIndex(),m.weight());
        for(int i=0;i<v.length;i+=8)
            sink.addVertex(pose,v[i],v[i+1],v[i+2]).setColor(-1).setUv(v[i+3],v[i+4])
                .setOverlay(overlay).setLight(light).setNormal(pose,v[i+5],v[i+6],v[i+7]);
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
}
