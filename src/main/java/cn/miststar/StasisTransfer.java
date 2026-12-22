package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 交换罐内状态，罐体各自保留材质和名字，配方预览不读写世界档案
final class StasisTransfer extends CustomRecipe {
    StasisTransfer(CraftingBookCategory category) {super(category);}

    private record Pair(int sourceSlot,ItemStack source,ItemStack destination,boolean spent) {}

    private static Pair pair(CraftingInput grid) {
        if (grid.ingredientCount()!=2) return null;
        int source=-1;
        ItemStack destination=ItemStack.EMPTY;
        boolean spent=false;
        for (int i=0;i<grid.size();i++) {
            var stack=grid.getItem(i);
            if (stack.isEmpty()) continue;
            var metal=StasisJar.metal(stack);
            if (metal==null) return null;
            if (stack.is(metal.filled.get())) {
                if (source>=0 || stack.getCount()!=1 || !StasisJar.preview(stack).hasUUID("StasisToken")) return null;
                source=i;
            } else {
                spent=stack.is(metal.spent.get());
                if ((!spent && !stack.is(metal.ready.get())) || StasisJar.preview(stack).contains("StasisToken")) return null;
                destination=stack;
            }
        }
        return source<0?null:new Pair(source,grid.getItem(source),destination,spent);
    }

    @Override public boolean canCraftInDimensions(int width,int height) {return width*height>=2;}
    @Override public boolean matches(CraftingInput grid,Level level) {return pair(grid)!=null;}

    @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider registries) {
        var jars=pair(grid);
        return jars==null?ItemStack.EMPTY:StasisJar.transfer(jars.source,jars.destination);
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
        var rest=NonNullList.withSize(grid.size(),ItemStack.EMPTY);
        var jars=pair(grid);
        if (jars!=null) rest.set(jars.sourceSlot,StasisJar.emptied(jars.source,jars.spent));
        return rest;
    }

    @Override public RecipeSerializer<?> getSerializer() {return FieldRecipes.STASIS_TRANSFER.get();}
}
