package cn.miststar;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 使用流晶碎片作为不消耗媒质研磨天命晶片制取染料
final class CrystalDyeRecipe implements CraftingRecipe {
    private final CraftingBookCategory category;
    private final Ingredient crystal;
    private final ItemStack result;
    private NonNullList<Ingredient> cachedIngredients;

    CrystalDyeRecipe(CraftingBookCategory category, Ingredient crystal, ItemStack result) {
        this.category = category;
        this.crystal = crystal;
        this.result = result;
    }

    private static Item grinder() {
        return Wildlife.get("flowing_crystal_reclaimed_shell");
    }

    @Override
    public CraftingBookCategory category() {
        return category;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public boolean matches(CraftingInput grid, Level level) {
        if (grid.ingredientCount() != 2) return false;
        boolean hasCrystal = false, hasGrinder = false;
        Item tool = grinder();
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (!hasGrinder && stack.is(tool)) hasGrinder = true;
            else if (!hasCrystal && crystal.test(stack)) hasCrystal = true;
            else return false;
        }
        return hasCrystal && hasGrinder;
    }

    @Override
    public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
        NonNullList<ItemStack> rest = NonNullList.withSize(grid.size(), ItemStack.EMPTY);
        Item tool = grinder();
        for (int i = 0; i < grid.size(); i++) {
            if (grid.getItem(i).is(tool)) rest.set(i, new ItemStack(tool));
        }
        return rest;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        if (cachedIngredients == null) {
            cachedIngredients = NonNullList.create();
            cachedIngredients.add(crystal);
            cachedIngredients.add(Ingredient.of(grinder()));
        }
        return cachedIngredients;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return FieldRecipes.CRYSTAL_DYE.get();
    }

    static final class Serializer implements RecipeSerializer<CrystalDyeRecipe> {
        private static final MapCodec<CrystalDyeRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(r -> r.category),
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(r -> r.crystal),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)
        ).apply(inst, CrystalDyeRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, CrystalDyeRecipe> STREAM = StreamCodec.composite(
                CraftingBookCategory.STREAM_CODEC, r -> r.category,
                Ingredient.CONTENTS_STREAM_CODEC, r -> r.crystal,
                ItemStack.STREAM_CODEC, r -> r.result,
                CrystalDyeRecipe::new
        );

        @Override
        public MapCodec<CrystalDyeRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CrystalDyeRecipe> streamCodec() {
            return STREAM;
        }
    }
}
