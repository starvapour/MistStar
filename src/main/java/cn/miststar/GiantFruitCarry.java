package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class GiantFruitCarry {
    private static final float PITCH=-.9f;
    private static final float SIZE=.82f;

    private GiantFruitCarry() {}

    private static boolean fruit(ItemStack stack) {
        return stack.getItem() instanceof GiantFruit;
    }

    // 双手共托一颗，使用另一只手的弓、盾等物品时让出姿势
    public static ItemStack held(AbstractClientPlayer player) {
        if (player.isUsingItem()) return fruit(player.getUseItem())?player.getUseItem():ItemStack.EMPTY;
        if (fruit(player.getMainHandItem())) return player.getMainHandItem();
        return fruit(player.getOffhandItem())?player.getOffhandItem():ItemStack.EMPTY;
    }

    public static void pose(AbstractClientPlayer player,PlayerModel<?> model,float partial) {
        var stack=held(player);
        if (stack.isEmpty()) return;
        float age=player.tickCount+partial;
        float pitch=PITCH+.015f*Mth.sin(age*.09f)
                +.025f*player.walkAnimation.speed(partial)*Mth.cos(player.walkAnimation.position(partial)*1.33f);
        if (player.isUsingItem()) pitch-=.18f+.025f*Mth.cos(age*1.6f);
        // 两种臂宽的内缘相同，胸甲的袖口则向内多占一像素
        float spread=stack.is(Wildlife.get(NativeCrops.GIANT_VINE))?.23f:.215f;
        if (player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem) spread+=.13f;
        model.rightArm.setRotation(pitch,model.body.yRot+spread,0);
        model.leftArm.setRotation(pitch,model.body.yRot-spread,0);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    public static void render(AbstractClientPlayer player,PlayerModel<?> model,ItemStack stack,
                              PoseStack pose,MultiBufferSource buffers,int light) {
        // 以两肩中点为支点，跟随转身、蹲下和进食时的抬臂
        pose.pushPose();
        pose.translate(0,model.rightArm.y/16,0);
        pose.mulPose(Axis.YP.rotation(model.body.yRot));
        pose.mulPose(Axis.XP.rotation(model.rightArm.xRot-PITCH));
        pose.translate(0,1.5f/16,-11.15f/16);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        if (stack.is(Wildlife.get(NativeCrops.GIANT_VINE))) pose.mulPose(Axis.YP.rotationDegrees(-90));
        pose.scale(SIZE,SIZE,SIZE);
        Minecraft.getInstance().getItemRenderer().renderStatic(player,stack,ItemDisplayContext.NONE,false,
                pose,buffers,player.level(),light,OverlayTexture.NO_OVERLAY,player.getId());
        pose.popPose();
    }
}
