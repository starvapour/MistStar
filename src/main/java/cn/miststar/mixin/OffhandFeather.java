package cn.miststar.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public final class OffhandFeather {
    @Unique private static final ResourceLocation FEATHER=ResourceLocation.fromNamespaceAndPath("miststar","admin_feather");

    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$hideOffhandFeather(LivingEntity entity,ItemStack stack,ItemDisplayContext context,
                                             HumanoidArm arm,PoseStack pose,MultiBufferSource buffers,int light,CallbackInfo ci) {
        if (arm!=entity.getMainArm() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(FEATHER)) ci.cancel();
    }
}
