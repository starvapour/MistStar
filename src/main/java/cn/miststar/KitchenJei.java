package cn.miststar;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

@JeiPlugin
public final class KitchenJei implements IModPlugin {
    private record Station(String key,RecipeType<KitchenBook.Recipe> type) {
        Station(String id) { this(id,new RecipeType<>(Cocoon.id("kitchen/"+id),KitchenBook.Recipe.class)); }
    }

    private final List<Station> stations=Kitchen.STATIONS.stream().map(Station::new).toList();

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("kitchen"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        for (var station:stations) {
            var icon=gui.createDrawableItemStack(new ItemStack(Kitchen.block(station.key)));
            registration.addRecipeCategories(new Category(station,icon,gui.getRecipeArrow()));
        }
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var station:stations) registration.addRecipeCatalysts(station.type,Kitchen.block(station.key));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        for (var station:stations) registration.addRecipes(station.type,KitchenBook.of(station.key).recipes);
    }

    private record Category(Station station,IDrawable icon,IDrawable arrow) implements IRecipeCategory<KitchenBook.Recipe> {
        @Override public RecipeType<KitchenBook.Recipe> getRecipeType() { return station.type; }
        @Override public Component getTitle() { return Kitchen.block(station.key).getName(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 138; }
        @Override public int getHeight() { return 57; }
        @Override public ResourceLocation getRegistryName(KitchenBook.Recipe r) { return Cocoon.id("kitchen/"+r.dish().id()); }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,KitchenBook.Recipe r,IFocusGroup focus) {
            for (int i=0;i<r.inputs().size();i++)
                layout.addInputSlot(3+i%3*20,3+i/3*20).setStandardSlotBackground().addItemStack(new ItemStack(r.inputs().get(i)));
            layout.addInputSlot(43,23).setStandardSlotBackground().addItemStack(new ItemStack(Items.BOWL));
            if (!station.key.equals("skillet")) layout.addInputSlot(78,23).setStandardSlotBackground()
                    .setFluidRenderer(250,false,16,16).addFluidStack(Fluids.WATER,250);
            layout.addOutputSlot(116,13).setStandardSlotBackground().addItemStack(new ItemStack(r.plate()));
        }

        @Override public void draw(KitchenBook.Recipe r,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            arrow.draw(g,75,station.key.equals("skillet")?13:3);
            IndustrialJeiAssembly.fit(g,CuisineGuide.time(r.dish()),3,45,132,0xff374f5e);
        }
    }
}
