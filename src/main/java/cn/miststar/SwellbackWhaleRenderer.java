package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SwellbackWhaleRenderer extends EntityRenderer<SwellbackWhale> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/"+SwellbackWhale.ID+".png");
    private final SwellbackWhaleParts rig=new SwellbackWhaleParts();
    SwellbackWhaleRenderer(EntityRendererProvider.Context c){super(c);}
    @Override public ResourceLocation getTextureLocation(SwellbackWhale m){return SKIN;}
    @Override public void render(SwellbackWhale m,float yaw,float t,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        float scale=SwellbackWhaleGeometry.SCALE*m.getScale();
        rig.apply(m.phase(t),m.raise(t),m.mode()==SwellbackWhale.WEAK?1:0);
        pose.pushPose();
        pose.translate(0,m.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(t,m.yBodyRotO,m.yBodyRot)));
        pose.scale(-scale,-scale,scale);
        rig.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(m,0));
        pose.popPose();
        super.render(m,yaw,t,pose,buffers,light);
    }
}
