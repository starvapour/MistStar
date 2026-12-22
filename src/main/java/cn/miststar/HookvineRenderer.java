package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;

final class HookvineRenderer extends EntityRenderer<HookedVine> {
    private final ItemRenderer items;
    private final ItemStack vine=new ItemStack(Wildlife.get(HookedVine.ID));
    HookvineRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.19f;
        items=context.getItemRenderer();
        vine.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(2));
    }
    @Override public ResourceLocation getTextureLocation(HookedVine vine) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(HookedVine mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        float roll=mob.isAddedToLevel()?mob.rotation(partial):(mob.tickCount+partial)*2.4f;
        pose.translate(0,HookvineLift.height(roll),0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(roll));
        pose.scale(.66f,.66f,.66f);
        pose.translate(-.016,.11,.094);
        items.renderStatic(vine,ItemDisplayContext.NONE,light,LivingEntityRenderer.getOverlayCoords(mob,0),pose,draw,mob.level(),0);
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
