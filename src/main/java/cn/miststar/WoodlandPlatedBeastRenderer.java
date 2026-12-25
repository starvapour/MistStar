package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class WoodlandPlatedBeastRenderer extends EntityRenderer<WoodlandPlatedBeast> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/woodland_plated_beast.png");
    private static final ResourceLocation CASE=ResourceLocation.parse("miststar:textures/entity/woodland_plated_beast_pack.png");
    private final WoodlandPlatedBeastParts model=new WoodlandPlatedBeastParts();
    WoodlandPlatedBeastRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=1.15f;}
    @Override public ResourceLocation getTextureLocation(WoodlandPlatedBeast mob){return SKIN;}
    @Override public void render(WoodlandPlatedBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffer,int light){
        if(mob.isInvisible())return;
        boolean preview=!mob.isAddedToLevel();
        float age=preview?mob.tickCount+partial:mob.walkAnimation.position(partial)*4.6f;
        float speed=preview?1-mob.bend(partial):Math.min(1,mob.walkAnimation.speed(partial)*2);
        model.animate(age,mob.bend(partial),speed);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float scale=mob.getScale();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        pose.translate(0,WoodlandPlatedBeastGeometry.FLOOR*WoodlandPlatedBeastGeometry.SCALE*scale/16,0);
        pose.scale(-scale,-scale,scale);
        model.root.render(pose,buffer.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        model.positionPack(pose);
        var gear=buffer.getBuffer(RenderType.entityCutoutNoCull(CASE));
        if(mob.loaded())model.pack.render(pose,gear,light,overlay);
        model.positionHead(pose);
        model.eyes.render(pose,gear,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffer,light);
    }
}
