package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class PrismBeetleRenderer extends EntityRenderer<PrismBeetle> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/prism_beetle_field.png");
    private final ModelPart root=PrismBeetleParts.bakeField();
    PrismBeetleRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.055f;}
    @Override public ResourceLocation getTextureLocation(PrismBeetle mob){return SKIN;}
    @Override public void render(PrismBeetle mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible())return;
        var dir=mob.normal();
        boolean bark=dir!=Direction.UP;
        var orientation=bark?Axis.YP.rotationDegrees(-dir.toYRot()).mul(Axis.XP.rotationDegrees(90))
                :Axis.YP.rotationDegrees(180-yaw);
        float crawl=bark?0f:Math.min(1f,(float)mob.getDeltaMovement().horizontalDistance()*20f);
        PrismBeetleParts.animate(root,mob.tickCount+partial,crawl);
        pose.pushPose();
        if(bark)pose.translate(-dir.getStepX()*mob.getBbWidth()*.5,mob.getBbHeight()*.5,-dir.getStepZ()*mob.getBbWidth()*.5);
        pose.mulPose(orientation);
        float scale=PrismBeetleGeometry.FIELD_MAGNIFICATION*mob.getScale();
        pose.scale(-scale,-scale,scale);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        root.render(pose,out,light,overlay);
        Vec3 eye=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(mob.lens()).normalize();
        var local=new Quaternionf(orientation).conjugate().transform(new Vector3f((float)eye.x,(float)eye.y,(float)eye.z));
        PrismBeetleParts.drawCrystal(pose,out,new PrismBeetleGeometry.Vec(-local.x,-local.y,local.z),1,
                mob.focusing()?LightTexture.FULL_BRIGHT:light,overlay,mob.focusing());
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
