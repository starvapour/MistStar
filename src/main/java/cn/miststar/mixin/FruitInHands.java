package cn.miststar.mixin;

import cn.miststar.GiantFruitCarry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class FruitInHands {
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$carryFruit(PoseStack pose,MultiBufferSource buffers,int light,LivingEntity entity,
                                     float stride,float speed,float partial,float age,float yaw,float pitch,CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player)
                || !(((ItemInHandLayer<?,?>)(Object)this).getParentModel() instanceof PlayerModel<?> model)) return;
        var stack=GiantFruitCarry.held(player);
        if (stack.isEmpty()) return;
        GiantFruitCarry.render(player,model,stack,pose,buffers,light);
        ci.cancel();
    }
}
