package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class LivingVineRenderer extends EntityRenderer<LivingVine> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/living_vine_octopod.png");
    private static final LivingVineRig[] RIG=new LivingVineRig[37];
    static {for(int i=0;i<RIG.length;i++)RIG[i]=LivingVineRig.sample(i);}
    LivingVineRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.17f;}
    @Override public ResourceLocation getTextureLocation(LivingVine mob){return SKIN;}
    @Override public void render(LivingVine m,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        pose.pushPose();
        int mode=m.mode();
        float angle=mode>=LivingVine.CLIMB?m.face().toYRot():Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(-angle));
        float k=m.getScale();pose.scale(k,k,k);
        var surface=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var p=pose.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        int phase=m.tickCount/(m.isAddedToLevel() && mode==LivingVine.GROUND && m.getDeltaMovement().horizontalDistanceSqr()<.001?6:2)%8;
        int frame=mode==LivingVine.HANG?24+m.step():mode*8+phase;
        for(var face:RIG[frame].faces){
            var n=face.normal();
            for(int i=0;i<4;i++){
                var v=switch(i){case 0->face.a();case 1->face.b();case 2->face.c();default->face.d();};
                surface.addVertex(p,(float)v.x(),(float)v.y(),(float)v.z()).setColor(255,255,255,255)
                        .setUv((face.u()+(i>=2?face.w():0))/64f,(face.v()+(i==1||i==2?face.h():0))/64f)
                        .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
            }
        }
        pose.popPose();
        super.render(m,yaw,partial,pose,buffers,light);
    }
}
