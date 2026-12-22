package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;

final class SphereAlgaRenderer extends EntityRenderer<SphereAlga> {
    private final ItemRenderer items;
    private final ItemStack shell=new ItemStack(Wildlife.get("giant_sphere_alga"));
    SphereAlgaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items=ctx.getItemRenderer();
        shadowRadius=.3f;
    }
    @Override public ResourceLocation getTextureLocation(SphereAlga mob) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(SphereAlga mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        pose.translate(0,.46875,0);
        pose.scale(.985f,.985f,.985f);
        pose.mulPose(Axis.ZP.rotationDegrees((mob.tickCount+partial)*1.35f));
        pose.mulPose(Axis.YP.rotationDegrees(mob.getId()*37));
        items.renderStatic(shell,ItemDisplayContext.NONE,light,LivingEntityRenderer.getOverlayCoords(mob,0),pose,buffers,mob.level(),0);
        pose.popPose();
        if (mob.rootId()>=0)
            SkyRootRenderer.render(mob,partial,pose,buffers,light,!mob.isAddedToLevel() || entityRenderDispatcher.distanceToSqr(mob)<256);
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
