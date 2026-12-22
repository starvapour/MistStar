package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

final class IceBurrowerRenderer extends EntityRenderer<IceBurrower> {
    private final ModelPart root=IceBurrowerParts.bake();
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/ice_burrower.png");
    IceBurrowerRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(IceBurrower e) { return SKIN; }

    @Override public void render(IceBurrower e,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (e.isInvisible()) return;
        boolean world=e.isAddedToLevel();
        boolean striking=e.state()==IceBurrower.EXPOSED;
        float time=e.tickCount+partial;
        float progress=e.age()+partial;
        boolean close=!world || e.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())<100;
        IceBurrowerParts.animate(root,time,striking?1:.56f,e.state()==IceBurrower.RETREAT?1:.42f);
        var body=root.getChild("body");
        for (int i=0;i<6;i++) {
            var row=body.getChild("cilia"+i);
            row.visible=close;
            row.xRot=-.5f+.34f*Mth.sin(time*.62f+i*.9f);
        }
        for (String side:new String[]{"p","n"}) for (int i=0;i<10;i++)
            body.getChild("head").getChild("barbel_"+side+i).visible=close;
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        pose.pushPose();
        pose.translate(0,.12,0);
        float scale=.183f/IceBurrowerGeometry.SCALE;
        if (e.state()==IceBurrower.SHADOW) {
            // A translucent, moving silhouette on the actual exposed ice face, even on opaque blue ice.
            var face=e.face();
            pose.pushPose();
            pose.mulPose(face.getRotation());
            boolean snow=e.level().getBlockState(e.blockPosition().relative(face)).is(Blocks.SNOW);
            pose.translate(0,.507+(snow?.125:0),0);
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw+Mth.sin(time*.32f)*12));
            float k=scale*(1.2f+.32f*Math.min(1,progress/14));
            pose.scale(k,-.026f,k);
            int color=((int)Math.min(216,90+progress*9)<<24)|0x284263;
            root.render(pose,draw.getBuffer(RenderType.entityTranslucent(SKIN)),light,overlay,color);
            pose.popPose();
        }
        if (world) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            if (striking && e.face()==Direction.UP)
                pose.mulPose(Axis.XP.rotationDegrees(74-4*progress));
            else if (e.state()==IceBurrower.FREE && e.onGround()) pose.mulPose(Axis.ZP.rotationDegrees(74));
        }
        pose.scale(scale,-scale,scale);
        root.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        pose.popPose();
        super.render(e,yaw,partial,pose,draw,light);
    }
}
