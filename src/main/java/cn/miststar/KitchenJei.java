package cn.miststar;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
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
        private static final int FUEL_Y=59;
        private static final String FUEL_SLOT="stove_fuel";
        @Override public RecipeType<KitchenBook.Recipe> getRecipeType() { return station.type; }
        @Override public Component getTitle() { return Kitchen.block(station.key).getName(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 158; }
        @Override public int getHeight() { return 78; }
        @Override public ResourceLocation getRegistryName(KitchenBook.Recipe r) { return Cocoon.id("kitchen/"+r.dish().id()); }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,KitchenBook.Recipe r,IFocusGroup focus) {
            for (int i=0;i<r.inputs().size();i++)
                layout.addInputSlot(3+i%3*20,3+i/3*20).setStandardSlotBackground().addItemStack(new ItemStack(r.inputs().get(i)));
            layout.addInputSlot(43,23).setStandardSlotBackground().addItemStack(new ItemStack(Items.BOWL));
            if (!station.key.equals("skillet")) layout.addInputSlot(88,23).setStandardSlotBackground()
                    .setFluidRenderer(KitchenCore.WATER_COST,false,16,16).addFluidStack(Fluids.WATER,KitchenCore.WATER_COST);
            layout.addOutputSlot(136,13).setStandardSlotBackground().addItemStack(new ItemStack(r.plate()));
            // 余热可以接着用，燃料仅作冷灶开火示例，不计入每道菜的固定用料
            var samples=List.of(new ItemStack(Items.CHARCOAL),new ItemStack(Items.COAL)).stream()
                    .filter(stack->burn(stack)>=r.dish().ticks()).toList();
            if (!samples.isEmpty()) layout.addSlot(RecipeIngredientRole.RENDER_ONLY,30,FUEL_Y)
                    .setSlotName(FUEL_SLOT).setStandardSlotBackground().addItemStacks(samples)
                    .addRichTooltipCallback((view,tip)->fuelHint(tip,r,view.getDisplayedItemStack().orElse(ItemStack.EMPTY)));
        }

        private static int burn(ItemStack sample) {
            return sample.getBurnTime(net.minecraft.world.item.crafting.RecipeType.SMELTING);
        }

        private static void fuelHint(ITooltipBuilder tip,KitchenBook.Recipe r,ItemStack sample) {
            tip.add(Kitchen.text("fuel"));
            if (sample.isEmpty()) return;
            int total=burn(sample);
            if (total>=r.dish().ticks()) tip.add(Kitchen.text("heat",total-r.dish().ticks(),total));
        }

        private static ItemStack sample(IRecipeSlotsView slots) {
            return slots.findSlotByName(FUEL_SLOT).flatMap(slot->slot.getDisplayedItemStack()).orElse(ItemStack.EMPTY);
        }

        @Override public void getTooltip(ITooltipBuilder tip,KitchenBook.Recipe r,IRecipeSlotsView slots,double mx,double my) {
            if (my>=FUEL_Y-2) fuelHint(tip,r,sample(slots));
        }

        @Override public void draw(KitchenBook.Recipe r,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            arrow.draw(g,85,station.key.equals("skillet")?13:3);
            IndustrialJeiAssembly.fit(g,CuisineGuide.time(r.dish()),3,45,152,0xff374f5e);
            g.fill(3,55,155,56,0x5589603b);
            var stack=sample(slots);
            int total=stack.isEmpty()?0:burn(stack);
            if (total<r.dish().ticks()) {
                IndustrialJeiAssembly.fit(g,Kitchen.text("phase.fuel"),3,FUEL_Y+4,152,0xff77411b);
                return;
            }
            IndustrialJeiAssembly.fit(g,Component.translatable("menu.miststar.grid.fuel"),3,FUEL_Y+4,24,0xff77411b);
            var heat=Kitchen.text("progress",Component.translatable("menu.miststar.grid.heat_label"),total-r.dish().ticks(),total);
            IndustrialJeiAssembly.fit(g,heat,52,FUEL_Y+4,103,0xff77411b);
        }
    }
}
