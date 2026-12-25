package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class FeatherMotion implements IClientItemExtensions {
    private AdminFeatherRenderer renderer;

    @SubscribeEvent public static void hideOffhand(RenderHandEvent event) {
        if (event.getHand()==InteractionHand.OFF_HAND && event.getItemStack().getItem() instanceof AdminFeather)
            event.setCanceled(true);
    }

    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (renderer == null) renderer = new AdminFeatherRenderer();
        return renderer;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return hand == InteractionHand.OFF_HAND ? HumanoidModel.ArmPose.EMPTY : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        float time = (player.tickCount % 160 + partial)*Mth.TWO_PI/160;
        float sign = arm == HumanoidArm.RIGHT ? 1 : -1;
        float fade = (1-swing)*(1-equip);
        pose.translate(0, Mth.sin(time*2)*0.012F*fade, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(sign*1.8F*Mth.sin(time)*fade));
        return false;
    }
}
