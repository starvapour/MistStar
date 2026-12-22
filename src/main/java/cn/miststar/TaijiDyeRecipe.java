package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 将左黑右白的太极鸟双翼标本分羽取出黑色染料并在合成格留下一份白色染料
final class TaijiDyeRecipe extends CustomRecipe {
    private NonNullList<Ingredient> cachedIngredients;

    TaijiDyeRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Item wing() {
        return Wildlife.get("taiji_bird_wing_observation");
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public boolean matches(CraftingInput grid, Level level) {
        if (grid.ingredientCount() != 1) return false;
        Item target = wing();
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            if (!stack.isEmpty()) return stack.is(target);
        }
        return false;
    }

    @Override
    public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
        return new ItemStack(Items.BLACK_DYE);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
        NonNullList<ItemStack> rest = NonNullList.withSize(grid.size(), ItemStack.EMPTY);
        Item target = wing();
        for (int i = 0; i < grid.size(); i++) {
            if (grid.getItem(i).is(target)) rest.set(i, new ItemStack(Items.WHITE_DYE));
        }
        return rest;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        if (cachedIngredients == null) {
            cachedIngredients = NonNullList.create();
            cachedIngredients.add(Ingredient.of(wing()));
        }
        return cachedIngredients;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(Items.BLACK_DYE);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return FieldRecipes.TAIJI_DYE.get();
    }
}
