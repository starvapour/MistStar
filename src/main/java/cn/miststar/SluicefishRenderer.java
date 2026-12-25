package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.SluicefishGeometry.*;

final class SluicefishRenderer extends EntityRenderer<Sluicefish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/sluicefish.png");
    private final Face[][][] cache=new Face[4][CYCLE][];
    SluicefishRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(Sluicefish fish) { return SKIN; }
    @Override public void render(Sluicefish fish,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        int mode=fish.mode(), t=Math.floorMod(fish.tickCount+(fish.isAddedToLevel()?fish.getId():0),CYCLE);
        if (cache[mode][t]==null) cache[mode][t]=sample(t,mode).toArray(Face[]::new);
        stack.pushPose();
        stack.translate(0,fish.getBbHeight()*.5,0);
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float pitch=Mth.clamp(Mth.lerp(partial,fish.xRotO,fish.getXRot()),-MAX_PITCH,MAX_PITCH);
        stack.mulPose(Axis.XP.rotationDegrees(-pitch));
        float size=fish.getScale()*UNIT;
        stack.scale(-size,-size,size);
        var p=stack.last();
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(fish,0);
        for (var f:cache[mode][t]) {
            var n=f.n();
            float u=(f.u()+Math.signum(f.w())*.025f)/ATLAS,v=(f.v()+.025f)/ATLAS;
            float U=(f.u()+f.w()-Math.signum(f.w())*.025f)/ATLAS,V=(f.v()+f.h()-.025f)/ATLAS;
            for(int i=0;i<4;i++) {
                var q=switch(i) {case 0->f.a();case 1->f.b();case 2->f.c();default->f.d();};
                out.addVertex(p,q.x(),q.y(),q.z()).setColor(255,255,255,255).setUv(i==0 || i==3?u:U,i<2?v:V)
                    .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
            }
        }
        stack.popPose();
        super.render(fish,yaw,partial,stack,buffers,light);
    }
}
