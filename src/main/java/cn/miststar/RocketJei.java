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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class RocketJei implements IModPlugin {
    private record Line(String machine,RecipeType<Rocket.Recipe> type) {
        Line(String machine) { this(machine,new RecipeType<>(Cocoon.id("aerospace/"+machine),Rocket.Recipe.class)); }
    }

    private final List<Line> lines=RocketPlan.IDS.stream().filter(id->!id.equals(RocketPlan.PAD)).map(Line::new).toList();

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("aerospace"); }

    @Override public void registerCategories(IRecipeCategoryRegistration r) {
        var gui=r.getJeiHelpers().getGuiHelper();
        for (var line:lines) {
            var icon=gui.createDrawableItemStack(new ItemStack(Rocket.get(line.machine)));
            r.addRecipeCategories(new Category(line,icon,gui.getRecipeArrow()));
        }
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        for (var line:lines) r.addRecipeCatalysts(line.type,Rocket.get(line.machine));
    }

    @Override public void registerRecipes(IRecipeRegistration r) {
        for (var line:lines) r.addRecipes(line.type,Rocket.recipes(line.machine));
    }

    private record Category(Line line,IDrawable icon,IDrawable arrow) implements IRecipeCategory<Rocket.Recipe> {
        @Override public RecipeType<Rocket.Recipe> getRecipeType() { return line.type; }
        @Override public Component getTitle() { return Rocket.get(line.machine).getDescription(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 132; }
        @Override public int getHeight() { return 58; }
        @Override public ResourceLocation getRegistryName(Rocket.Recipe r) {
            return Cocoon.id("aerospace/"+line.machine+"/"+BuiltInRegistries.ITEM.getKey(r.result().getItem()).getPath());
        }
        @Override public void setRecipe(IRecipeLayoutBuilder layout,Rocket.Recipe recipe,IFocusGroup focus) {
            for (int i=0;i<recipe.inputs().size();i++)
                layout.addInputSlot(3+i%3*20,3+i/3*20).setStandardSlotBackground().addItemStack(recipe.inputs().get(i));
            layout.addOutputSlot(110,13).setStandardSlotBackground().addItemStack(recipe.result());
        }
        @Override public void draw(Rocket.Recipe r,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            arrow.draw(g,72,13);
            IndustrialJeiAssembly.fit(g,Component.translatable("pda.miststar.work_time",r.ticks()/20),3,46,125,0xff374f5e);
        }
    }
}
