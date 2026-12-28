package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import static cn.miststar.IndustrialJeiAssembly.fit;
import static cn.miststar.IndustrialJeiAssembly.text;

@JeiPlugin
public final class GridPowerJei implements IModPlugin {
    private record Fuel(String group,List<ItemStack> items) {}

    private record Source(String kind,int minimum,Factories.Line line,RecipeType<Fuel> type) {
        Source(String kind) {
            this(kind,kind.equals(MachineGuide.ISOTOPE)?3:2,Factories.NONE,
                    new RecipeType<>(Cocoon.id("machine/"+kind),Fuel.class));
        }
        Source(Factories.Plan plan) {
            this(plan.kind(),plan.tier(),new Factories.Line(plan.id(),0,0,0),
                    new RecipeType<>(Cocoon.id("factory/"+plan.id()),Fuel.class));
        }
        boolean station() { return !line.id().isEmpty(); }
        boolean renewable() { return PowerStation.renewable(line,kind); }
        boolean bucket() { return kind.equals("geothermal_generator"); }
        boolean tower() { return line.id().equals("solar"); }
        String id() { return station()?line.id():kind; }
        ItemStack core(int tier) { return new ItemStack(Machines.item(MachineGuide.TIERS.get(tier)+"_"+kind)); }
        ItemStack icon() { return station()?new ItemStack(Machines.item("factory_"+id())):core(minimum); }

        // 只缓存燃料分类，热更新后即使两组数值相同也不能合并
        List<Fuel> recipes(List<ItemStack> samples) {
            if (renewable()) return List.of(new Fuel("environment",List.of()));
            var groups=new TreeMap<String,List<ItemStack>>();
            for (var stack:samples) {
                String group=PowerStation.fuelGroup(line,kind,stack);
                if (!group.isEmpty()) groups.computeIfAbsent(group,key->new ArrayList<>()).add(stack);
            }
            return groups.entrySet().stream().map(e->new Fuel(e.getKey(),e.getValue())).toList();
        }
    }
    private static final List<Source> SOURCES=Stream.concat(
            MachineGuide.POWER.stream().filter(kind->!kind.equals("cell")).map(Source::new),
            Factories.PLANS.stream().filter(Factories.Plan::power).map(Source::new)).toList();

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("grid_power"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        for (var source:SOURCES)
            registration.addRecipeCategories(new Category(source,gui.createDrawableItemStack(source.icon())));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var source:SOURCES) {
            if (source.station()) {
                var head=source.icon().getItem();
                registration.addRecipeCatalysts(source.type,head);
                registration.addRecipeCatalysts(IndustrialJeiAssembly.TYPE,head);
            }
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++)
                registration.addRecipeCatalysts(source.type,source.core(tier).getItem());
        }
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var samples=BuiltInRegistries.ITEM.stream().map(ItemStack::new).toList();
        for (var source:SOURCES) registration.addRecipes(source.type,source.recipes(samples));
    }

    private record Category(Source source,IDrawable icon) implements IRecipeCategory<Fuel> {
        @Override public RecipeType<Fuel> getRecipeType() { return source.type; }
        @Override public ResourceLocation getRegistryName(Fuel fuel) {
            return Cocoon.id("jei/generator/"+source.id()+"/"+fuel.group);
        }
        @Override public Component getTitle() {
            return Component.translatable(source.station()?"factory.miststar.plan."+source.id():"atlas.miststar.machine_"+source.kind);
        }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return footer()+(source.station()?25:12); }
        private int row(int tier) { return 41+19*(tier-source.minimum); }
        private int footer() { return row(MachineGuide.TIERS.size())+1; }
        private int power(int tier) { return PowerStation.production(source.line,source.kind,tier); }
        private int energy(Fuel fuel,int tier) {
            return PowerStation.yieldFE(source.line,source.kind,tier,fuel.items.getFirst());
        }
        private Component detail() { return FactoryPlansScreen.powerDetail(source.id()); }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Fuel fuel,IFocusGroup focuses) {
            if (source.station()) IndustrialJeiAssembly.openButton(extras,source.id(),source.minimum,footer()+11);
        }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Fuel fuel,IFocusGroup focuses) {
            if (source.tower()) layout.addInputSlot(3,5).setStandardSlotBackground()
                    .setFluidRenderer(1000,false,16,16).addFluidStack(Fluids.WATER,1000)
                    .addRichTooltipCallback((slot,tip)->tip.add(detail()));
            if (!fuel.items.isEmpty()) layout.addInputSlot(3,5).setStandardSlotBackground().addItemStacks(fuel.items)
                    .addRichTooltipCallback((slot,tip)->tip.add(detail()));
            if (source.bucket()) layout.addOutputSlot(146,5).setOutputSlotBackground().addItemStack(new ItemStack(Items.BUCKET))
                    .addRichTooltipCallback((slot,tip)->tip.add(detail()));
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int core=tier;
                layout.addSlot(RecipeIngredientRole.CATALYST,3,row(core)).setStandardSlotBackground()
                        .addItemStack(source.core(core))
                        .addRichTooltipCallback((slot,tip)->{
                            if (!source.renewable()) tip.add(text("power_fuel").copy().append(" · "+energy(fuel,core)+" FE"));
                            tip.add(text("power_rate").copy().append(" · "+power(core)+" FE/t"));
                            tip.add(text("power_limit").copy().append(" · "+PowerStation.rate(source.line,core)+" FE/t"));
                            if (source.tower()) tip.add(Component.translatable("factory.miststar.plan.intake",PowerTuning.waterRate(core)));
                            tip.add(detail());
                        });
            }
        }

        private static void cell(GuiGraphics g,Component label,int x,int y,int width,int color) {
            int pad=Math.max(0,(width-Minecraft.getInstance().font.width(label))/2);
            fit(g,label,x+pad,y,width,color);
        }

        @Override public void draw(Fuel fuel,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            boolean free=source.renewable();
            int start=free && !source.tower()?2:23;
            fit(g,text("machine",source.core(source.minimum).getHoverName()),start,9,(source.bucket()?138:166)-start,0x205453);
            g.fill(2,27,166,39,0xffb1b1b1);
            int x=free?24:74,w=free?70:46;
            if (!free) cell(g,text("per_item"),22,29,51,0x303030);
            cell(g,text("rated"),x,29,w,0x303030);
            cell(g,text("transfer"),x+w,29,w,0x303030);
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int y=row(tier)+4;
                if (!free) cell(g,Component.literal(Integer.toString(energy(fuel,tier))),22,y,51,0x205453);
                cell(g,Component.literal(Integer.toString(power(tier))),x,y,w,0x823318);
                cell(g,Component.literal(Integer.toString(PowerStation.rate(source.line,tier))),x+w,y,w,0x205453);
            }
            fit(g,FactoryPlansScreen.powerHint(source.id()),2,footer(),164,0x205453);
            if (source.station()) fit(g,text("line",source.icon().getHoverName()),2,footer()+13,111,0x214e83);
        }

        @Override public void getTooltip(ITooltipBuilder tip,Fuel fuel,IRecipeSlotsView slots,double mx,double my) {
            if (source.station() && my>=footer()+11) {
                if (mx<116) tip.add(text("line_help"));
            } else if (my>=27 && my<footer()-2 && mx>=22) {
                tip.add(text(source.renewable()?"power_environment":"power_base"));
                if (source.station()) tip.add(FactoryPlansScreen.upgradeHint(source.renewable()));
            } else if (my>=footer()-2 || my<27 && mx>=22 && mx<139) tip.add(detail());
        }
    }
}
