package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class HandInsectRenderer extends EntityRenderer<HandInsect> {
    private final ItemRenderer items;
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/skeletal_hand_insect.png");
    private static final HandInsectRig[] RIG=new HandInsectRig[24];
    static {for(int i=0;i<RIG.length;i++)RIG[i]=HandInsectRig.sample(i);}
    HandInsectRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.095f;items=ctx.getItemRenderer();}
    @Override public ResourceLocation getTextureLocation(HandInsect mob){return SKIN;}
    @Override public void render(HandInsect m,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        pose.pushPose();
        float angle=Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(-angle));
        float k=m.getScale();pose.scale(k,k,k);
        var surface=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var p=pose.last();
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        int phase=m.tickCount/(m.posture()==2?1:m.posture()==1?3:2)%8;
        int frame=m.posture()*8+phase;
        for(var face:RIG[frame].faces){
            var n=face.normal();
            for(int i=0;i<4;i++){
                var v=switch(i){case 0->face.a();case 1->face.b();case 2->face.c();default->face.d();};
                surface.addVertex(p,(float)v.x(),(float)v.y(),(float)v.z()).setColor(255,255,255,255)
                        .setUv((face.u()+(i>=2?face.w():0))/64f,(face.v()+(i==1||i==2?face.h():0))/64f)
                        .setOverlay(overlay).setLight(light).setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
            }
        }
        if(!m.getMainHandItem().isEmpty()){
            pose.translate(0,.049,.102);
            pose.mulPose(Axis.XP.rotationDegrees(70));
            pose.scale(.099f,.099f,.099f);
            items.renderStatic(m.getMainHandItem(),net.minecraft.world.item.ItemDisplayContext.NONE,light,overlay,pose,buffers,m.level(),0);
        }
        pose.popPose();
        super.render(m,yaw,partial,pose,buffers,light);
    }
}
