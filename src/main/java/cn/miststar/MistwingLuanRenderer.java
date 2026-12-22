package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.MistwingLuanGeometry.Pass;
import cn.miststar.MistwingLuanParts.Veil;

final class MistwingLuanRenderer extends EntityRenderer<MistwingLuan> {
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/mistwing_luan.png");
    private static final ResourceLocation MIST=ResourceLocation.parse("miststar:textures/entity/mistwing_luan_wing_mist.png");
    private final ModelPart body=MistwingLuanParts.bake(Pass.BODY);
    private final ModelPart mist=MistwingLuanParts.bake(Pass.WING_MIST);
    MistwingLuanRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius=.15f; }
    @Override public ResourceLocation getTextureLocation(MistwingLuan mob) { return BODY; }
    @Override public void render(MistwingLuan mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        int state=mob.mode();
        float age=mob.tickCount+partial;
        float glide=state==MistwingLuan.TEND?0:state==MistwingLuan.BRUSH?.42f:1;
        float lift=state==MistwingLuan.TEND?.122f:.255f;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,lift*mob.getScale(),0);
        pose.scale(-mob.getScale(),-mob.getScale(),mob.getScale());
        MistwingLuanParts.animate(body,Pass.BODY,age,glide,Veil.ON);
        MistwingLuanParts.animate(mist,Pass.WING_MIST,age,glide,Veil.ON);
        body.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        mist.render(pose,draw.getBuffer(RenderType.entityTranslucent(MIST)),light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
