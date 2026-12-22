package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class FeatherMotion implements IClientItemExtensions {
    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        float time = (player.tickCount % 160 + partial)*Mth.TWO_PI/160;
        float sign = arm == HumanoidArm.RIGHT ? 1 : -1;
        float fade = (1-swing)*(1-equip);
        pose.translate(0, Mth.sin(time*2)*0.018F*fade, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(sign*2.4F*Mth.sin(time)*fade));
        pose.mulPose(Axis.YP.rotationDegrees(sign*3F*Mth.sin(time*2)*fade));
        return false;
    }
}
