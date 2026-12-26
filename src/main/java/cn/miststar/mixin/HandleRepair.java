package cn.miststar.mixin;

import cn.miststar.ToolHandles;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RepairItemRecipe.class)
abstract class HandleRepair {
    // 原版合并修理取较高的耐久上限，但会重建物品并丢掉木柄标记
    @Inject(method="assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",at=@At("RETURN"),remap=false)
    private void miststar$repairHandle(CraftingInput input, HolderLookup.Provider registries, CallbackInfoReturnable<ItemStack> result) {
        var stack=result.getReturnValue();
        if (!stack.isEmpty() && input.items().stream().anyMatch(ToolHandles::reinforced)) ToolHandles.reinforce(stack);
    }
}
