package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.GroundshieldWingBeastGeometry.*;

final class IronwingRenderer extends EntityRenderer<Ironwing> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private static final float[][] CACHE=new float[11*17][];
    IronwingRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.72f;}
    @Override public ResourceLocation getTextureLocation(Ironwing mob){return SKIN;}
    private static float[] vertices(int plate,int walk){
        int index=plate*17+walk+1;
        if(CACHE[index]!=null)return CACHE[index];
        var mesh=posed(walk<0?-1:walk*STUDY_CYCLE/16,Math.min(1,plate*.2),Math.max(0,(plate-5)*.2));
        float[] data=new float[mesh.triangles().size()*24];
        int i=0;
        for(var face:mesh.triangles()){
            Point a=face.a().p(),b=face.b().p(),c=face.c().p();
            Point n=b.sub(a).cross(c.sub(a)).unit();
            for(var v:new Vertex[]{face.a(),face.b(),face.c()}){
                data[i++]=(float)(UNIT*v.p().x());data[i++]=(float)(UNIT*v.p().y());data[i++]=(float)(UNIT*v.p().z());
                data[i++]=(float)v.u();data[i++]=(float)v.v();
                data[i++]=(float)n.x();data[i++]=(float)n.y();data[i++]=(float)n.z();
            }
        }
        return CACHE[index]=data;
    }
    @Override public void render(Ironwing mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        float scale=mob.getScale();
        pose.scale(scale,scale,scale);
        var buf=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var p=pose.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        int step=mob.display || mob.getDeltaMovement().horizontalDistanceSqr()<.001?-1:
                ((int)((mob.tickCount+partial)*1.24f)&15);
        float[] v=vertices(mob.poseIndex(),step);
        for(int i=0;i<v.length;i+=24)for(int j=0;j<4;j++){
            int k=i+Math.min(j,2)*8;
            buf.addVertex(p,v[k],v[k+1],v[k+2]).setColor(255,255,255,255).setUv(v[k+3],v[k+4])
                .setOverlay(overlay).setLight(light).setNormal(p,v[k+5],v[k+6],v[k+7]);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
