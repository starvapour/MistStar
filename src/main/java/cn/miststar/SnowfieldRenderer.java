package cn.miststar;

import cn.miststar.client.model.GlacierShadowBeastLayer;
import cn.miststar.client.model.SnowfieldFurballLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

final class SnowfieldRenderer {
    private static ResourceLocation texture(String name) {
        return ResourceLocation.parse("miststar:textures/entity/"+name+".png");
    }
    private static void draw(LivingEntity mob,float yaw,float scale,ModelPart root,ResourceLocation texture,
                             PoseStack pose,MultiBufferSource buffers,int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-scale,-scale,scale);
        pose.translate(0,-1.5,0);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(texture)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
    }
    static final class Puff extends EntityRenderer<SnowPuff> {
        private static final ResourceLocation WHITE=texture(SnowPuff.ID),UMBER=texture(SnowPuff.ID+"_umber");
        private final ModelPart root=SnowfieldFurballLayer.createBodyLayer().bakeRoot();

        Puff(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.27f; }
        @Override public ResourceLocation getTextureLocation(SnowPuff mob) { return mob.umber()?UMBER:WHITE; }
        @Override public void render(SnowPuff mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
            if (mob.isInvisible()) return;
            float time=mob.frozen()?0:mob.tickCount+partial;
            float drive=mob.frozen()?0:Math.min(1,mob.walkAnimation.speed(partial)*2);
            SnowfieldFurballLayer.animate(root,mob.walkAnimation.position(partial)*1.4f,time*.15f,drive,
                    drive>.7f?1:0,mob.frozen() || time%91>87?1:0);
            pose.pushPose();
            pose.translate(0,mob.lift(partial),0);
            draw(mob,yaw,mob.isBaby()?.305f:.61f,root,getTextureLocation(mob),pose,buffers,light);
            if (mob.frozen()) {
                pose.translate(-.36,0,-.36);
                pose.scale(.72f,.63f,.72f);
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.ICE.defaultBlockState(),
                        pose,buffers,light,OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
            super.render(mob,yaw,partial,pose,buffers,light);
        }
    }
    static final class Shade extends EntityRenderer<FrostShade> {
        private static final ResourceLocation DEFAULT=texture(FrostShade.ID),SLATE=texture(FrostShade.ID+"_slate");
        private final GlacierShadowBeastLayer model = new GlacierShadowBeastLayer();

        Shade(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=.52f; }
        @Override public ResourceLocation getTextureLocation(FrostShade mob) { return mob.slate()?SLATE:DEFAULT; }
        @Override public void render(FrostShade mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
            if (mob.isInvisible()) return;
            float age=mob.age()+partial;
            float bow=mob.mode()==FrostShade.FEED ?
                    Mth.clamp(age/10,0,1)*Mth.clamp((40-age)/14,0,1) : 0;
            float breath=mob.mode()==FrostShade.BREATH ? Mth.sin(Mth.PI*Mth.clamp(age/24,0,1)) : 0;
            float gaze=Mth.clamp(Mth.wrapDegrees(mob.getYHeadRot()-yaw),-22,22)*Mth.DEG_TO_RAD;
            model.animate(mob.tickCount+partial,mob.walkAnimation.position(partial)*1.7f,
                    Math.min(1,mob.walkAnimation.speed(partial)*1.6f),gaze,bow,breath);
            draw(mob,yaw,1,model.root,getTextureLocation(mob),pose,buffers,light);
            super.render(mob,yaw,partial,pose,buffers,light);
        }
    }
}
