package cn.miststar.mixin;

import cn.miststar.ToolHandles;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GrindstoneMenu.class)
abstract class HandleGrindstone {
    // 砂轮沿用第一格的组件，第二格提供的峋铁柄也要与较高上限一起保留
    @Inject(method="mergeItems",at=@At("RETURN"),remap=false)
    private void miststar$mergeHandles(ItemStack first, ItemStack second, CallbackInfoReturnable<ItemStack> result) {
        if (!result.getReturnValue().isEmpty() && ToolHandles.reinforced(second)) ToolHandles.reinforce(result.getReturnValue());
    }
}
