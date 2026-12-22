package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class TowelMotion implements IClientItemExtensions {
    public static final EnumProxy<HumanoidModel.ArmPose> WAVE=new EnumProxy<>(
            HumanoidModel.ArmPose.class,false,(IArmPoseTransformer)(model,entity,arm)->{
        var limb=arm==HumanoidArm.RIGHT?model.rightArm:model.leftArm;
        float sign=arm==HumanoidArm.RIGHT?1:-1;
        float t=entity.tickCount*.39f;
        limb.xRot=-2.82f+.16f*Mth.cos(t*2);
        limb.yRot=sign*.12f;
        limb.zRot=-sign*(.52f+.48f*Mth.sin(t));
    });

    @Override public HumanoidModel.ArmPose getArmPose(LivingEntity player,InteractionHand hand,ItemStack stack) {
        return player.isUsingItem() && player.getUsedItemHand()==hand ? WAVE.getValue() : null;
    }

    @Override public boolean applyForgeHandTransform(PoseStack pose,LocalPlayer player,HumanoidArm arm,
                                                     ItemStack stack,float partial,float equip,float swing) {
        // 让绒面接受柔和的正面漫反射，保留玩家位置的天空光和方块光
        pose.last().normal().identity().rotateX(-1.18f);
        if (!player.isUsingItem() || player.getUseItem()!=stack) return false;
        float age=player.getTicksUsingItem()+partial;
        float t=age*.39f;
        float sign=arm==HumanoidArm.RIGHT?1:-1;
        float wave=Mth.sin(t)*Math.min(1,age/5);
        // 围绕原版手持位置转腕，保留原版物品的上下装备动画
        float x=sign*.56f,y=-.52f-.6f*equip;
        pose.translate(x+sign*.085f*wave,y+.035f*wave*wave,-.72f);
        pose.mulPose(Axis.ZP.rotationDegrees(sign*27*wave));
        pose.mulPose(Axis.YP.rotationDegrees(sign*10*wave));
        pose.translate(-x,-y,.72f);
        return false;
    }
}
