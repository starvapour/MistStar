package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class BloomDye extends CustomRecipe {
    BloomDye(CraftingBookCategory category) { super(category); }
    @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=1; }
    private static ItemStack flower(CraftingInput grid) {
        if (grid.ingredientCount()!=1) return ItemStack.EMPTY;
        for (int i=0;i<grid.size();i++) {
            var stack=grid.getItem(i);
            if (stack.is(Shore.block("cloud_bloom_flower").asItem())) return stack;
        }
        return ItemStack.EMPTY;
    }
    @Override public boolean matches(CraftingInput grid,Level level) {
        return !flower(grid).isEmpty();
    }
    @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider registries) {
        var bloom=flower(grid);
        return bloom.isEmpty()?ItemStack.EMPTY:new ItemStack(Shore.Bloom.dye(bloom));
    }
    @Override public RecipeSerializer<?> getSerializer() { return FieldRecipes.BLOOM_DYE.get(); }
}
