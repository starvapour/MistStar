package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;

final class InsectRenderer<T extends Mob> extends EntityRenderer<T> {
    private static final ResourceLocation TRIPOD=ResourceLocation.parse("miststar:textures/entity/tripod_mantid.png");
    private static final ResourceLocation SILK=ResourceLocation.parse("miststar:textures/entity/silkfoot.png");
    private static final ResourceLocation GLOW=ResourceLocation.parse("miststar:textures/entity/silkfoot_emissive.png");
    private final ModelPart model;
    private final ModelPart[] joints;
    InsectRenderer(EntityRendererProvider.Context ctx,boolean large) {
        super(ctx);
        model=large?TripodMantidParts.bake():SilkfootParts.bake();
        var nodes=new java.util.HashMap<String,ModelPart>();
        nodes.put("",model);
        int count=large?TripodMantidGeometry.SECTIONS.size():SilkfootGeometry.SECTIONS.size();
        joints=new ModelPart[count];
        for (int i=0;i<count;i++) {
            String id=large?TripodMantidGeometry.SECTIONS.get(i).id():SilkfootGeometry.SECTIONS.get(i).id();
            String parent=large?TripodMantidGeometry.SECTIONS.get(i).parent():SilkfootGeometry.SECTIONS.get(i).parent();
            joints[i]=nodes.get(parent).getChild(id);
            nodes.put(id,joints[i]);
        }
        shadowRadius=large?.45f:0;
    }
    @Override public ResourceLocation getTextureLocation(T mob) { return mob instanceof Silkfoot?SILK:TRIPOD; }
    @Override public void render(T mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float age=mob.tickCount+partial;
        boolean preview=!mob.isAddedToLevel();
        pose.pushPose();
        if (mob instanceof Silkfoot silk) {
            var face=preview?Direction.UP:silk.attached();
            pose.translate(0,mob.getBbHeight()/2,0);
            if (face==Direction.DOWN) pose.mulPose(Axis.ZP.rotationDegrees(180));
            if (face.getAxis().isHorizontal()) {
                pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(90));
            } else pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            // The six foot tips lie in the mounting plane, irrespective of orientation.
            pose.translate(0,preview?.042:(face.getAxis().isHorizontal()?mob.getBbWidth():mob.getBbHeight())*.5,0);
            pose.scale(1,-1,1);
            float extension=preview?.8f+.2f*(float)Math.sin(age*.07):silk.strand();
            SilkfootParts.animate(model,joints,age,extension);
            if (!preview && silk.reeling()) model.getChild("body").xScale*=1+.28f*(1-extension);
            model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SILK)),light,overlay);
            SilkfootParts.drawWeakGlow(model,pose,buffers.getBuffer(SilkfootParts.weakGlowType(GLOW)),overlay,true);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.scale(1,-1,1);
            float stride=preview?.78f:Math.clamp(mob.walkAnimation.speed(partial)*2,0,1);
            TripodMantidParts.animate(model,joints,preview?age*2:mob.walkAnimation.position(partial)*4,stride);
            if (!preview && !mob.onGround()) {
                for (String arm:new String[]{"left_arm","right_arm"}) model.getChild("body").getChild(arm).xRot-=.53f;
            }
            model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TRIPOD)),light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
