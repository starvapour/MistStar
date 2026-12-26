package cn.miststar.mixin;

import cn.miststar.ToolHandles;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmithingTransformRecipe.class)
abstract class HandleUpgrade {
    @Inject(method="assemble(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",at=@At("RETURN"),remap=false)
    private void miststar$upgradeHandle(SmithingRecipeInput input, HolderLookup.Provider registries, CallbackInfoReturnable<ItemStack> result) {
        var stack=result.getReturnValue();
        if (ToolHandles.reinforced(input.base()) && stack.getItem() instanceof TieredItem tool && tool.getTier()==Tiers.NETHERITE)
            ToolHandles.reinforce(stack);
    }
}
