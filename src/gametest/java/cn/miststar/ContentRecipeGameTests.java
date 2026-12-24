package cn.miststar;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every crafting and cooking recipe of the mod with fixed ingredients accepts them and makes something no other recipe takes over, and advancements reward only recipes that exist. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ContentRecipeGameTests {
    private ContentRecipeGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> contentRecipes() {
        return List.of(
                ContentCases.sweep("every_crafting_recipe_works", ContentRecipeGameTests::crafting),
                ContentCases.sweep("every_cooking_recipe_works", ContentRecipeGameTests::cooking),
                ContentCases.sweep("advancements_unlock_existing_recipes", ContentRecipeGameTests::unlocks));
    }

    private static List<RecipeHolder<?>> own(GameTestHelper helper) {
        return helper.getLevel().getRecipeManager().getOrderedRecipes().stream().filter(recipe -> recipe.id().getNamespace().equals("miststar")).toList();
    }

    /** The mod's own special recipes choose their ingredients in code; the suites of their systems cover them. */
    private static void crafting(GameTestHelper helper, List<String> problems) {
        var level = helper.getLevel();
        for (var holder : own(helper)) {
            if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.isSpecial() || recipe.getIngredients().isEmpty()) continue;
            var stacks = examples(recipe.getIngredients());
            if (stacks == null) {
                problems.add(holder.id() + " has an ingredient no item matches");
                continue;
            }
            var input = recipe instanceof ShapedRecipe shaped ? CraftingInput.of(shaped.getWidth(), shaped.getHeight(), stacks) : CraftingInput.of(3, 3, fill(stacks));
            if (!recipe.matches(input, level)) {
                problems.add(holder.id() + " does not accept its own ingredients");
                continue;
            }
            var result = recipe.assemble(input, level.registryAccess());
            if (result.isEmpty()) problems.add(holder.id() + " makes nothing");
            var chosen = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
            if (!ItemStack.matches(result, chosen.value().assemble(input, level.registryAccess())))
                problems.add(holder.id() + " loses to " + chosen.id() + " with " + stacks);
        }
    }

    private static void cooking(GameTestHelper helper, List<String> problems) {
        for (var type : List.of(RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING)) cooking(helper, type, problems);
    }

    private static <T extends AbstractCookingRecipe> void cooking(GameTestHelper helper, RecipeType<T> type, List<String> problems) {
        var level = helper.getLevel();
        for (var holder : level.getRecipeManager().getAllRecipesFor(type)) {
            if (!holder.id().getNamespace().equals("miststar")) continue;
            var ingredient = holder.value().getIngredients().getFirst();
            if (ingredient.hasNoItems()) {
                problems.add(holder.id() + " has an ingredient no item matches");
                continue;
            }
            for (var stack : ingredient.getItems()) {
                var input = new SingleRecipeInput(stack);
                var result = holder.value().assemble(input, level.registryAccess());
                if (result.isEmpty()) problems.add(holder.id() + " makes nothing");
                var chosen = level.getRecipeManager().getRecipeFor(type, input, level);
                if (chosen.isEmpty()) problems.add(holder.id() + " does not accept " + stack);
                else if (!ItemStack.matches(result, chosen.get().value().assemble(input, level.registryAccess())))
                    problems.add(holder.id() + " loses to " + chosen.get().id() + " with " + stack);
            }
        }
    }

    /** Every reward names a recipe, and all recipes but the listed ones are the reward of an advancement. */
    private static void unlocks(GameTestHelper helper, List<String> problems) {
        var locked = own(helper).stream().map(recipe -> recipe.id().getPath()).collect(Collectors.toCollection(HashSet::new));
        for (var advancement : helper.getLevel().getServer().getAdvancements().getAllAdvancements())
            if (advancement.id().getNamespace().equals("miststar"))
                for (var recipe : advancement.value().rewards().recipes()) {
                    if (helper.getLevel().getRecipeManager().byKey(recipe).isEmpty()) problems.add(advancement.id() + " unlocks the missing recipe " + recipe);
                    if (recipe.getNamespace().equals("miststar")) locked.remove(recipe.getPath());
                }
        ContentCases.compare("recipe without unlock", ExpectedContent.list("content/recipes_without_unlock"), locked, problems);
    }

    /** One matching item for each ingredient, in turn where several match, or null when an ingredient matches none. */
    private static List<ItemStack> examples(NonNullList<Ingredient> ingredients) {
        var stacks = new ArrayList<ItemStack>();
        for (var ingredient : ingredients) {
            if (ingredient.isEmpty()) {
                stacks.add(ItemStack.EMPTY);
                continue;
            }
            if (ingredient.hasNoItems()) return null;
            stacks.add(ingredient.getItems()[stacks.size() % ingredient.getItems().length].copyWithCount(1));
        }
        return stacks;
    }

    private static List<ItemStack> fill(List<ItemStack> stacks) {
        var grid = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int slot = 0; slot < stacks.size(); slot++) grid.set(slot, stacks.get(slot));
        return grid;
    }
}
