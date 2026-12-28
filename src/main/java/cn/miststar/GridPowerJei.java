package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import static cn.miststar.IndustrialJeiAssembly.fit;
import static cn.miststar.IndustrialJeiAssembly.text;

@JeiPlugin
public final class GridPowerJei implements IModPlugin {
    private record Fuel(int base,List<ItemStack> items) {}
    private static final RecipeType<Fuel> TYPE=new RecipeType<>(Cocoon.id("machine/generator"),Fuel.class);
    private record Station(Factories.Plan plan,Factories.Line line,RecipeType<Fuel> type) {
        Station(Factories.Plan plan) {
            this(plan,new Factories.Line(plan.id(),0,0,0),new RecipeType<>(Cocoon.id("factory/"+plan.id()),Fuel.class));
        }
        ItemStack head() { return new ItemStack(Machines.item("factory_"+plan.id())); }
    }
    private static final List<Station> STATIONS=Factories.PLANS.stream().filter(p->p.kind().equals("generator"))
            .map(Station::new).toList();

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("grid_power"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new Category(gui.createDrawableItemStack(generator(2))));
        for (var station:STATIONS)
            registration.addRecipeCategories(new Plant(station,gui.createDrawableItemStack(station.head())));
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(GridPowerScreen.class,new IGuiContainerHandler<GridPowerScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(GridPowerScreen screen) { return screen.planAreas(); }
        });
    }

    private static ItemStack generator(int tier) {
        return new ItemStack(Machines.item(MachineGuide.TIERS.get(tier)+"_generator"));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (int tier=2;tier<=5;tier++) registration.addRecipeCatalysts(TYPE,generator(tier).getItem());
        for (var station:STATIONS) {
            var head=station.head().getItem();
            registration.addRecipeCatalysts(station.type,head);
            registration.addRecipeCatalysts(IndustrialJeiAssembly.TYPE,head);
            for (int tier=station.plan.tier();tier<=5;tier++)
                registration.addRecipeCatalysts(station.type,generator(tier).getItem());
        }
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        // 以实际可接收的燃料逐项归组，同一栏中每份原料的发电量相同
        var groups=new TreeMap<Integer,List<ItemStack>>();
        for (var item:BuiltInRegistries.ITEM) {
            var sample=new ItemStack(item);
            int fuel=GridPower.baseFuel(sample);
            if (fuel>0) groups.computeIfAbsent(fuel,key->new ArrayList<>()).add(sample);
        }
        var fuels=groups.entrySet().stream().map(e->new Fuel(e.getKey(),e.getValue())).toList();
        registration.addRecipes(TYPE,fuels);
        for (var station:STATIONS) {
            if (station.plan.id().equals("fusion")) {
                var fuel=new ItemStack(PowerStation.fusionFuel());
                registration.addRecipes(station.type,List.of(new Fuel(PowerStation.yieldFE(station.line,5,fuel),List.of(fuel))));
            } else registration.addRecipes(station.type,fuels);
        }
    }

    // 每列对应一个可装入这套机组的核心，数值直接取自无插件时的发电逻辑
    private record Plant(Station station,IDrawable icon) implements IRecipeCategory<Fuel> {
        @Override public RecipeType<Fuel> getRecipeType() { return station.type; }
        @Override public ResourceLocation getRegistryName(Fuel fuel) {
            return Cocoon.id("jei/generator/"+station.plan.id()+"/"+fuel.base);
        }
        @Override public Component getTitle() { return Component.translatable("factory.miststar.plan."+station.plan.id()); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 98; }

        private int column() { return 108/(6-station.plan.tier()); }
        private int left(int tier) { return 58+(tier-station.plan.tier())*column(); }
        private int energy(Fuel fuel,int tier) { return PowerStation.yieldFE(station.line,tier,fuel.items.getFirst()); }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Fuel fuel,IFocusGroup focuses) {
            layout.addInputSlot(3,3).setStandardSlotBackground().addItemStacks(fuel.items)
                    .addRichTooltipCallback((slot,tip)->tip.add(text("power_base")));
            for (int tier=station.plan.tier();tier<=5;tier++) {
                int core=tier;
                layout.addSlot(RecipeIngredientRole.CATALYST,left(core)+column()/2-8,24)
                        .setStandardSlotBackground().addItemStack(generator(core))
                        .addRichTooltipCallback((slot,tip)->{
                            tip.add(text("power_fuel").copy().append(" · "+energy(fuel,core)+" FE"));
                            tip.add(text("power_rate").copy().append(" · "+PowerStation.production(station.line,core)+" FE/t"));
                            tip.add(text("power_limit").copy().append(" · "+PowerStation.rate(station.line,core)+" FE/t"));
                            tip.add(Component.translatable("factory.miststar.plan.grid"));
                        });
            }
        }

        private void value(GuiGraphics g,int tier,int y,int amount) {
            int width=column()-2;
            var label=Component.literal(Integer.toString(amount));
            int pad=Math.max(0,(width-Minecraft.getInstance().font.width(label))/2);
            fit(g,label,left(tier)+1+pad,y,width,0x205453);
        }

        @Override public void draw(Fuel fuel,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            fit(g,text("machine",generator(station.plan.tier()).getHoverName()),23,7,143,0x205453);
            g.fill(2,43,166,44,0xff909090);
            fit(g,text("power_fuel").copy().append(" FE"),2,47,54,0x303030);
            fit(g,text("power_rate").copy().append(" FE/t"),2,60,54,0x303030);
            fit(g,text("power_limit").copy().append(" FE/t"),2,73,54,0x303030);
            for (int tier=station.plan.tier();tier<=5;tier++) {
                value(g,tier,47,energy(fuel,tier));
                value(g,tier,60,PowerStation.production(station.line,tier));
                value(g,tier,73,PowerStation.rate(station.line,tier));
            }
            fit(g,text("line",station.head().getHoverName()),2,87,164,0x214e83);
        }

        @Override public void getTooltip(ITooltipBuilder tip,Fuel fuel,IRecipeSlotsView slots,double mx,double my) {
            if (my>=85) tip.add(text("line_help"));
            else if (my>=43) {
                tip.add(text("power_base"));
                tip.add(Component.translatable("factory.miststar.plan.grid"));
            }
        }
    }

    private record Category(IDrawable icon) implements IRecipeCategory<Fuel> {
        @Override public RecipeType<Fuel> getRecipeType() { return TYPE; }
        @Override public ResourceLocation getRegistryName(Fuel fuel) { return Cocoon.id("jei/generator/"+fuel.base()); }
        @Override public Component getTitle() { return Component.translatable("menu.miststar.grid.jei"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 82; }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Fuel fuel,IFocusGroup focuses) {
            layout.addInputSlot(5,32).setStandardSlotBackground().addItemStacks(fuel.items());
        }

        @Override public void draw(Fuel fuel,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            var font=Minecraft.getInstance().font;
            for (int tier=2;tier<=5;tier++) {
                int y=3+(tier-2)*20;
                g.renderItem(generator(tier),33,y);
                String amount=GridPower.yieldFE(fuel.base(),tier)+" FE";
                String power=GridPower.production(tier)+" FE/t";
                g.drawString(font,amount,54,y+4,0x205453,false);
                g.drawString(font,power,166-font.width(power),y+4,0x823318,false);
            }
        }

        @Override public void getTooltip(ITooltipBuilder tooltip,Fuel fuel,IRecipeSlotsView slots,double mx,double my) {
            if (mx>=33 && mx<49 && my>=3 && my<79 && (my-3)%20<16)
                tooltip.add(generator(2+(int)(my-3)/20).getHoverName());
        }
    }
}
