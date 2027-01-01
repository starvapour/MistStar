package cn.miststar;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

@JeiPlugin
public final class ResearchJei implements IModPlugin {
    private enum Collision { BEAM }
    private static final RecipeType<Collision> TYPE=new RecipeType<>(Cocoon.id(Research.COLLIDER),Collision.class);

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("research"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        var icon=gui.createDrawableItemStack(new ItemStack(Research.get(Research.COLLIDER)));
        registration.addRecipeCategories(new Category(icon,gui.getRecipeArrow()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(TYPE,Research.get(Research.COLLIDER));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE,List.of(Collision.BEAM));
    }

    private record Category(IDrawable icon,IDrawable arrow) implements IRecipeCategory<Collision> {
        @Override public RecipeType<Collision> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Research.get(Research.COLLIDER).getName(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 166; }
        @Override public int getHeight() { return 92; }
        @Override public ResourceLocation getRegistryName(Collision recipe) { return Cocoon.id("research/"+Research.DATA); }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Collision recipe,IFocusGroup focus) {
            var gas=new FluidStack(ReactorGases.hydrogen(),ResearchCore.GAS);
            IndustrialJeiGas.add(layout.addInputSlot(12,4).setStandardSlotBackground(),gas);
            IndustrialJeiGas.alias(layout,RecipeIngredientRole.INPUT,gas);
            layout.addOutputSlot(138,4).setStandardSlotBackground().addItemStack(new ItemStack(Wildlife.get(Research.DATA)))
                    .addRichTooltipCallback((view,tip)->tip.add(Research.text("data_port")));
        }

        @Override public void draw(Collision recipe,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            arrow.draw(g,78,4);
            IndustrialJeiAssembly.fit(g,Component.literal(ResearchCore.GAS+" mB"),33,8,42,0xff374f5e);
            IndustrialJeiAssembly.fit(g,Research.text("cycle"),4,27,158,0xff374f5e);
            IndustrialJeiAssembly.fit(g,Research.text("cycle_compute"),4,39,158,0xff374f5e);
            // 反物质只显示可选的入罐份数，不把它列成能放进背包的产物
            IndustrialJeiAssembly.fit(g,Research.text("antimatter").append(" × 1"),4,52,158,0xff116863);
            g.drawWordWrap(Minecraft.getInstance().font,Research.text("byproduct"),4,64,158,0xff374f5e);
        }
    }
}
