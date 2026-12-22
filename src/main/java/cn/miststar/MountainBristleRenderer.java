package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

final class MountainBristleRenderer extends EntityRenderer<MountainBristle.Ball> {
    private final BlockRenderDispatcher blocks;
    MountainBristleRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks=context.getBlockRenderDispatcher();
        shadowRadius=.25f;
    }
    @Override public ResourceLocation getTextureLocation(MountainBristle.Ball ball) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(MountainBristle.Ball ball,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (ball.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,ball.getBbHeight()*.5,0);
        var speed=ball.getDeltaMovement();
        pose.mulPose(Axis.YP.rotationDegrees((float)Math.toDegrees(Math.atan2(speed.x,speed.z))));
        pose.mulPose(Axis.XP.rotationDegrees((ball.tickCount+partial)*(ball.adult()?23:36)));
        pose.translate(-.5,-.5,ball.adult()?-.5:-.25);
        blocks.renderSingleBlock(MountainBristle.plant(!ball.adult(),Direction.SOUTH),pose,draw,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
