package cn.miststar;

import cn.miststar.client.model.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class CrystalRenderer extends EntityRenderer<FlowingCrystal> {
    CrystalRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.38f;
    }
    @Override public ResourceLocation getTextureLocation(FlowingCrystal obj) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/flowing_crystal/heart.png");
    }
    @Override public void render(FlowingCrystal obj,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (obj.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,obj.getBbHeight()*.51,0);
        var shapes=FlowingCrystalGeometry.Shape.values();
        var shape=shapes[Math.floorMod(obj.getUUID().hashCode(),shapes.length)];
        FlowingCrystalModel.draw(pose,buffers,0xf000f0,shape,obj.tickCount+partial,obj.getBbWidth()*.99,true,false);
        pose.popPose();
        super.render(obj,yaw,partial,pose,buffers,light);
    }
}
