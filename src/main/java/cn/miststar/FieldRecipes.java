package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FieldRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER,"miststar");
    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<AukStar>> AUK_STAR =
            TYPES.register("auk_star",() -> new SimpleCraftingRecipeSerializer<>(AukStar::new));

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<BloomDye>> BLOOM_DYE =
            TYPES.register("bloom_dye",()->new SimpleCraftingRecipeSerializer<>(BloomDye::new));

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<BloomPlanter.Recipe>> PLANTER =
            TYPES.register(BloomPlanter.ID,()->new SimpleCraftingRecipeSerializer<>(BloomPlanter.Recipe::new));

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, CrystalDyeRecipe.Serializer> CRYSTAL_DYE =
            TYPES.register("crystal_dye", CrystalDyeRecipe.Serializer::new);

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<TaijiDyeRecipe>> TAIJI_DYE =
            TYPES.register("taiji_dye", () -> new SimpleCraftingRecipeSerializer<>(TaijiDyeRecipe::new));

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<EquipmentEnergy.Charge>> EQUIPMENT_CHARGE =
            TYPES.register("equipment_charge",()->new SimpleCraftingRecipeSerializer<>(EquipmentEnergy.Charge::new));

    static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, SimpleCraftingRecipeSerializer<StasisTransfer>> STASIS_TRANSFER =
            TYPES.register("stasis_transfer",()->new SimpleCraftingRecipeSerializer<>(StasisTransfer::new));

    static void register(IEventBus bus) { TYPES.register(bus); }
}
