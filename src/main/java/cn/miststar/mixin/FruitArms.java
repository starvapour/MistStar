package cn.miststar.mixin;

import cn.miststar.GiantFruitCarry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class FruitArms {
    // 第一人称单独渲染手臂时也会调用玩家模型的 setupAnim，只在整身绘制时接管动作
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift=At.Shift.AFTER),remap=false)
    private void miststar$liftFruit(LivingEntity entity,float yaw,float partial,PoseStack pose,
                                    MultiBufferSource buffers,int light,CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player
                && ((LivingEntityRenderer<?,?>)(Object)this).getModel() instanceof PlayerModel<?> model)
            GiantFruitCarry.pose(player,model,partial);
    }
}
