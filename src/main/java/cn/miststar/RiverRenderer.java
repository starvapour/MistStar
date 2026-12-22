package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class RiverRenderer extends EntityRenderer<RiverFish> {
    private final ResourceLocation texture;
    private final ModelPart body;
    RiverRenderer(EntityRendererProvider.Context context,String name) {
        super(context);
        shadowRadius=.16f;
        texture=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+name+".png");
        body=switch(name) {
            case "canopy_fish" -> CanopyFishParts.bake();
            case "silver_bream" -> SilverBreamParts.bake();
            default -> MudstripeFishParts.bake();
        };
    }
    @Override public ResourceLocation getTextureLocation(RiverFish mob) { return texture; }
    private static float bodyScale(RiverFish mob) { return mob.striped()?1:mob.getScale(); }
    @Override protected float getShadowRadius(RiverFish mob) { return shadowRadius*bodyScale(mob); }
    @Override public void render(RiverFish mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        float age=mob.tickCount+partial;
        float speed=Math.min(1,.28f+(float)mob.getDeltaMovement().length()*5);
        boolean grip=mob.clinging();
        if (mob.golden()) CanopyFishParts.animate(body,age,speed,grip);
        else if (mob.striped()) {
            float elapsed=mob.tickCount-mob.leap+partial;
            float jump=elapsed>0 && elapsed<14?elapsed/14:0;
            MudstripeFishParts.animate(body,age,speed,jump,Mth.sin(jump*Mth.PI));
        } else SilverBreamParts.animate(body,age,speed,mob.isInWater()?speed:0);
        pose.pushPose();
        pose.translate(0,mob.golden()?0:mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob.onGround() && !mob.isInWater() && !grip) pose.mulPose(Axis.ZP.rotationDegrees(90));
        float scale=bodyScale(mob);
        pose.scale(scale,-scale,scale);
        body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(texture)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
