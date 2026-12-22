package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

// Vanilla checks the feather item directly. Only substitute in the temporary recipe input.
final class AukStar extends FireworkStarRecipe {
    AukStar(CraftingBookCategory category) { super(category); }

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> QUILLS=net.minecraft.tags.TagKey.create(
            Registries.ITEM,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar","quills"));

    private static CraftingInput substitute(CraftingInput grid) {
        var items = new java.util.ArrayList<ItemStack>(grid.size());
        for (int i=0;i<grid.size();i++) {
            var stack = grid.getItem(i);
            items.add(stack.is(QUILLS) ? new ItemStack(Items.FEATHER) : stack);
        }
        return CraftingInput.of(grid.width(),grid.height(),items);
    }

    @Override public boolean matches(CraftingInput grid, Level world) {
        for (int i=0;i<grid.size();i++) {
            if (!grid.getItem(i).is(Items.FEATHER) && grid.getItem(i).is(QUILLS)) return super.matches(substitute(grid),world);
        }
        return false;
    }

    @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider registries) {
        return super.assemble(substitute(grid),registries);
    }

    @Override public RecipeSerializer<?> getSerializer() { return FieldRecipes.AUK_STAR.get(); }
}
