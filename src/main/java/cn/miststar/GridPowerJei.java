package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static cn.miststar.IndustrialJeiAssembly.fit;
import static cn.miststar.IndustrialJeiAssembly.text;

@JeiPlugin
public final class GridPowerJei implements IModPlugin {
    private static final String MIX="deuterium_tritium";
    private static final int VOLUME=1000;
    private record Fuel(String group,List<ItemStack> items,FluidStack heat,GridHydrogen.Fuel burner,int cooling,boolean wet,int coolant) {
        Fuel(String group,List<ItemStack> items) { this(group,items,FluidStack.EMPTY,null,0,false,0); }
        Fuel(GridHydrogen.Fuel fluid,boolean wet) {
            this(fluid.id+"_gas"+(wet?"_recovery":""),List.of(),new FluidStack(fluid.fluid(),VOLUME),fluid,0,wet,0);
        }
        Fuel cooled(int mode) {
            return new Fuel(group+"_cooling_"+mode,items,heat,null,mode,false,0);
        }
        Fuel fission(int index) { return new Fuel(group+"_coolant_"+index,items,heat,null,0,false,index); }
        boolean mix() { return group.startsWith(MIX); }
        boolean steam() { return group.equals("steam") || group.startsWith("steam_coolant_"); }

        static Fuel hot(Fluid fluid) {
            var id=BuiltInRegistries.FLUID.getKey(fluid);
            return new Fuel("heat/"+id.getNamespace()+"/"+id.getPath(),List.of(),new FluidStack(fluid,1000),null,0,false,0);
        }

        Component temperature() {
            return heat.getHoverName().copy().append(" · "+HeatFluids.temperature(heat)+" °C");
        }
    }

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
        boolean geothermal() { return kind.equals("geothermal_generator"); }
        boolean tower() { return line.id().equals("solar"); }
        boolean fission() { return line.id().equals("fission"); }
        boolean fusion() { return line.id().equals("fusion"); }
        boolean turbine() { return line.id().equals(GridHydrogen.STATION); }
        boolean nuclear() { return fission() || fusion(); }
        boolean boiler() { return SteamCycle.produces(line.id()); }
        boolean cycle() { return boiler() || SteamCycle.accepts(line.id()); }
        String id() { return station()?line.id():kind; }
        ItemStack core(int tier) { return new ItemStack(Machines.item(MachineGuide.TIERS.get(tier)+"_"+kind)); }
        ItemStack icon() { return station()?new ItemStack(Machines.item("factory_"+id())):core(minimum); }

        // 只缓存燃料分类，热更新后即使两组数值相同也不能合并
        List<Fuel> recipes(List<ItemStack> samples) {
            var sources=ordinary(samples);
            if (!cycle()) return sources;
            var recipes=new ArrayList<>(sources);
            recipes.add(new Fuel("steam",List.of()));
            if (fission()) for (var fuel:List.copyOf(recipes)) {
                recipes.add(fuel.fission(1));
                recipes.add(fuel.fission(2));
            }
            return recipes;
        }

        private List<Fuel> ordinary(List<ItemStack> samples) {
            if (geothermal()) return HeatFluids.fuels().stream().map(Fuel::hot).toList();
            if (renewable()) return List.of(new Fuel("environment",List.of()));
            var groups=new TreeMap<String,List<ItemStack>>();
            for (var stack:samples) {
                String group=PowerStation.fuelGroup(line,kind,stack);
                if (!group.isEmpty()) groups.computeIfAbsent(group,key->new ArrayList<>()).add(stack);
            }
            var fuels=new ArrayList<Fuel>();
            groups.forEach((name,items)->fuels.add(new Fuel(name,items)));
            // 双气体同时消耗，不能与固态燃料放在同一轮换槽。
            if (fusion()) {
                fuels.add(new Fuel(MIX,List.of()));
                for (var fuel:List.copyOf(fuels)) {
                    fuels.add(fuel.cooled(1));
                    fuels.add(fuel.cooled(2));
                }
            }
            if (turbine() || !station() && kind.equals("generator")) for (var fluid:GridHydrogen.Fuel.values()) {
                fuels.add(new Fuel(fluid,false));
                if (turbine()) fuels.add(new Fuel(fluid,true));
            }
            return fuels;
        }
    }
    private static final List<Source> SOURCES=Stream.concat(
            MachineGuide.POWER.stream().filter(kind->!kind.equals("cell")).map(Source::new),
            Factories.PLANS.stream().filter(Factories.Plan::power).map(Source::new)).toList();

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("grid_power"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        for (var source:SOURCES)
            registration.addRecipeCategories(new Category(source,gui.createDrawableItemStack(source.icon()),gui.getRecipeArrow()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var source:SOURCES) {
            if (source.station()) {
                for (int tier=0;tier<=6;tier++) {
                    var head=Machines.item(Factories.id(source.id(),tier));
                    if (tier>=source.minimum && tier<6) registration.addRecipeCatalysts(source.type,head);
                    registration.addRecipeCatalysts(IndustrialJeiAssembly.TYPE,head);
                }
            }
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++)
                registration.addRecipeCatalysts(source.type,source.core(tier).getItem());
        }
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var samples=BuiltInRegistries.ITEM.stream().map(ItemStack::new).toList();
        for (var source:SOURCES) registration.addRecipes(source.type,source.recipes(samples));
    }

    private record Category(Source source,IDrawable icon,IDrawable arrow) implements IRecipeCategory<Fuel> {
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
        private int header() { return source.nuclear()?51:source.cycle() || source.turbine()?40:27; }
        private int row(int tier) { return header()+14+19*(tier-source.minimum); }
        private int footer() { return row(MachineGuide.TIERS.size())+1; }
        private int power(int tier) { return PowerStation.production(source.line,source.kind,tier); }
        private int electric(Fuel fuel,int tier) {
            return source.fission()?ReactorAccident.electric(power(tier)):NuclearFuel.power(power(tier),fuel.cooling);
        }
        private int batchHeat(Fuel fuel,int tier) {
            return PowerStation.yieldFE(source.line,source.kind,tier,fuel.items.getFirst());
        }
        private int energy(Fuel fuel,int tier) {
            if (source.geothermal()) return HeatFluids.yieldFE(source.line,tier,fuel.heat);
            if (fuel.burner!=null) return VOLUME*fuel.burner.energy(source.line);
            int base=fuel.mix()?PowerStation.gasYield(source.line):batchHeat(fuel,tier);
            return source.fission()?ReactorAccident.electric(base):NuclearFuel.batchEnergy(base,fuel.cooling);
        }
        private Component detail() { return source.fission()?grid("reactor_media"):FactoryPlansScreen.powerDetail(source.id()); }
        private Component note(Fuel fuel) {
            if (source.fission()) return grid("reactor_direct");
            if (fuel.cooling>0) return grid("cooling_rate",100+50*fuel.cooling,100+20*fuel.cooling);
            if (fuel.wet) return grid("recovery",SteamCycle.RECOVERY);
            if (fuel.burner==GridHydrogen.Fuel.HYDROGEN) return text("hydrogen_burn");
            if (fuel.burner!=null) return grid("burner_hint");
            return FactoryPlansScreen.powerHint(source.id());
        }
        private static Component grid(String key,Object... args) {
            return Component.translatable("menu.miststar.grid."+key,args);
        }

        private Component cycleHint() {
            if (source.fission()) return grid("reactor_steam");
            return source.boiler()?text("steam_heat_"+source.id()):text("steam_priority");
        }

        private Component exchange(Fuel fuel) {
            if (source.fission()) return grid("reactor_exchange",ReactorAccident.heatPerUnit(fuel.coolant));
            return source.boiler()?text("steam_cost",SteamCycle.HEAT):text("steam_yield",SteamCycle.YIELD);
        }

        private void steam(IRecipeLayoutBuilder layout,Fuel fuel) {
            boolean boiler=source.boiler();
            var steam=SteamCycle.gasStack(fuel.coolant,VOLUME);
            layout.addSlot(boiler?RecipeIngredientRole.INPUT:RecipeIngredientRole.OUTPUT,boiler?4:148,5).setStandardSlotBackground()
                    .setFluidRenderer(VOLUME,false,16,16).addFluidStack(SteamCycle.liquidStack(fuel.coolant,VOLUME).getFluid(),VOLUME)
                    .addRichTooltipCallback((slot,tip)->tip.add(exchange(fuel)));
            var role=boiler?RecipeIngredientRole.OUTPUT:RecipeIngredientRole.INPUT;
            var port=layout.addSlot(role,boiler?148:4,5).setStandardSlotBackground();
            IndustrialJeiGas.add(port,steam);
            IndustrialJeiGas.alias(layout,role,steam);
            port.addRichTooltipCallback((slot,tip)->{
                tip.add(exchange(fuel));
                tip.add(cycleHint());
            });
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int core=tier;
                layout.addSlot(RecipeIngredientRole.CATALYST,3,row(core)).setStandardSlotBackground()
                        .addItemStack(source.core(core)).addRichTooltipCallback((slot,tip)->{
                            tip.add(exchange(fuel));
                            tip.add(cycleHint());
                            tip.add(text(source.fission()?"coolant_tank":"steam_tank",PowerTuning.steamCapacity(),PowerTuning.gasRate(core)));
                            if (boiler) tip.add(text(source.fission()?"coolant_intake":"steam_intake",PowerTuning.waterRate(core)));
                            else tip.add(text("power_limit").copy().append(" · "+PowerStation.rate(source.line,core)+" FE/t"));
                        });
            }
        }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Fuel fuel,IFocusGroup focuses) {
            if (source.station()) IndustrialJeiAssembly.openButton(extras,source.id(),source.minimum,5,footer()+11);
        }

        private void gas(IRecipeSlotBuilder slot,Fluid fluid) {
            IndustrialJeiGas.add(slot.setStandardSlotBackground(),new FluidStack(fluid,NuclearFuel.BATCH));
            slot.addRichTooltipCallback((view,tip)->tip.add(detail()));
        }

        private void reactor(IRecipeLayoutBuilder layout,Fuel fuel) {
            if (fuel.cooling>0) {
                if (fuel.mix()) {
                    gas(layout.addInputSlot(3,16),ReactorGases.deuterium());
                    gas(layout.addInputSlot(26,16),ReactorGases.tritium());
                } else layout.addInputSlot(26,16).setStandardSlotBackground().addItemStacks(fuel.items);
                layout.addInputSlot(49,16).setStandardSlotBackground().setFluidRenderer(100,false,16,16)
                        .addFluidStack(NuclearFuel.liquid(),100).addRichTooltipCallback((view,tip)->tip.add(grid("cooling_hint")));
                if (fuel.cooling==2) layout.addSlot(RecipeIngredientRole.CATALYST,102,16).setStandardSlotBackground()
                        .addItemStack(new ItemStack(Machines.item("cryogenic_magnet")))
                        .addRichTooltipCallback((view,tip)->tip.add(grid("magnet_hint")));
                var result=layout.addOutputSlot(139,16).setStandardSlotBackground();
                IndustrialJeiGas.add(result,new FluidStack(ReactorGases.helium(),2*NuclearFuel.BATCH));
                result.addRichTooltipCallback((slot,tip)->tip.add(grid("cooling_hint")));
                return;
            }
            if (source.fission()) {
                layout.addInputSlot(6,16).setStandardSlotBackground().addItemStacks(fuel.items)
                        .addRichTooltipCallback((view,tip)->tip.add(grid("fission_fuel")));
                int amount=batchHeat(fuel,source.minimum)/8/ReactorAccident.heatPerUnit(fuel.coolant);
                if (amount>0) {
                    layout.addInputSlot(38,16).setStandardSlotBackground().setFluidRenderer(amount,false,16,16)
                            .addFluidStack(SteamCycle.liquidStack(fuel.coolant,amount).getFluid(),amount)
                            .addRichTooltipCallback((view,tip)->tip.add(exchange(fuel)));
                    var vapor=SteamCycle.gasStack(fuel.coolant,amount);
                    var gas=layout.addOutputSlot(98,16).setStandardSlotBackground();
                    IndustrialJeiGas.add(gas,vapor);
                    IndustrialJeiGas.alias(layout,RecipeIngredientRole.OUTPUT,vapor);
                    gas.addRichTooltipCallback((view,tip)->tip.add(detail()));
                }
                layout.addOutputSlot(120,16).setStandardSlotBackground().addItemStack(new ItemStack(Machines.item("spent_fuel_rod")))
                        .addRichTooltipCallback((view,tip)->tip.add(detail()));
                gas(layout.addOutputSlot(142,16),ReactorGases.tritium());
                return;
            }
            if (fuel.mix()) {
                gas(layout.addInputSlot(10,16),ReactorGases.deuterium());
                gas(layout.addInputSlot(46,16),ReactorGases.tritium());
            } else layout.addInputSlot(28,16).setStandardSlotBackground().addItemStacks(fuel.items)
                    .addRichTooltipCallback((view,tip)->tip.add(detail()));
            gas(layout.addOutputSlot(124,16),ReactorGases.helium());
        }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Fuel fuel,IFocusGroup focuses) {
            if (fuel.steam()) {
                steam(layout,fuel);
                return;
            }
            if (source.tower()) layout.addInputSlot(3,5).setStandardSlotBackground()
                    .setFluidRenderer(1000,false,16,16).addFluidStack(Fluids.WATER,1000)
                    .addRichTooltipCallback((slot,tip)->tip.add(detail()));
            if (source.nuclear()) reactor(layout,fuel);
            else if (fuel.burner!=null) {
                var slot=layout.addInputSlot(3,5).setStandardSlotBackground();
                if (fuel.burner.gas()) {
                    IndustrialJeiGas.add(slot,fuel.heat);
                    IndustrialJeiGas.alias(layout,RecipeIngredientRole.INPUT,fuel.heat);
                } else slot.setFluidRenderer(VOLUME,false,16,16).addFluidStack(fuel.heat.getFluid(),VOLUME);
                slot.addRichTooltipCallback((view,tip)->tip.add(note(fuel)));
                if (fuel.wet) {
                    int amount=energy(fuel,source.minimum)/SteamCycle.RECOVERY;
                    layout.addInputSlot(74,5).setStandardSlotBackground().setFluidRenderer(amount,false,16,16)
                            .addFluidStack(Fluids.WATER,amount).addRichTooltipCallback((view,tip)->tip.add(note(fuel)));
                    var vapor=new FluidStack(ReactorGases.steam(),amount);
                    IndustrialJeiGas.add(layout.addOutputSlot(146,5).setStandardSlotBackground(),vapor);
                    IndustrialJeiGas.alias(layout,RecipeIngredientRole.OUTPUT,vapor);
                }
            }
            else if (!fuel.items.isEmpty()) layout.addInputSlot(3,5).setStandardSlotBackground().addItemStacks(fuel.items)
                    .addRichTooltipCallback((slot,tip)->tip.add(detail()));
            if (source.geothermal()) layout.addInputSlot(3,5).setStandardSlotBackground()
                    .setFluidRenderer(1000,false,16,16).addFluidStack(fuel.heat.getFluid(),fuel.heat.getAmount())
                    .addRichTooltipCallback((slot,tip)->{
                        tip.add(fuel.temperature());
                        tip.add(detail());
                    });
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int core=tier;
                layout.addSlot(RecipeIngredientRole.CATALYST,3,row(core)).setStandardSlotBackground()
                        .addItemStack(source.core(core))
                        .addRichTooltipCallback((slot,tip)->{
                            if (source.geothermal()) {
                                tip.add(fuel.temperature());
                                tip.add(Component.literal("1000 mB · "+energy(fuel,core)+" FE"));
                                tip.add(text("heat_tank",PowerTuning.heatCapacity(core),PowerTuning.heatRate(core)));
                            } else if (!source.renewable()) tip.add(text(source.nuclear()?"power_batch":"power_fuel")
                                    .copy().append(" · "+energy(fuel,core)+" FE"));
                            tip.add(text("power_rate").copy().append(" · "+electric(fuel,core)+" FE/t"));
                            tip.add(text("power_limit").copy().append(" · "+PowerStation.rate(source.line,core)+" FE/t"));
                            if (source.tower()) tip.add(Component.translatable("factory.miststar.plan.intake",PowerTuning.waterRate(core)));
                            tip.add(fuel.burner!=null || fuel.cooling>0?note(fuel):detail());
                        });
            }
        }

        private static void cell(GuiGraphics g,Component label,int x,int y,int width,int color) {
            int pad=Math.max(0,(width-Minecraft.getInstance().font.width(label))/2);
            fit(g,label,x+pad,y,width,color);
        }

        @Override public void draw(Fuel fuel,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            if (fuel.steam()) {
                drawSteam(g,fuel);
                return;
            }
            boolean free=source.renewable();
            int start=source.nuclear() || free && !source.tower()?2:23;
            if (fuel.wet) {
                cell(g,Component.literal(VOLUME+" mB"),22,9,46,0x214e83);
                arrow.draw(g,116-arrow.getWidth()/2,13-arrow.getHeight()/2);
                fit(g,text("machine",source.core(source.minimum).getHoverName()),2,27,164,0x205453);
            } else fit(g,text("machine",source.core(source.minimum).getHoverName()),start,source.geothermal() || source.nuclear()?2:9,166-start,0x205453);
            if (source.geothermal()) fit(g,fuel.temperature(),start,14,166-start,0x823318);
            if (source.nuclear()) {
                arrow.draw(g,84-arrow.getWidth()/2,24-arrow.getHeight()/2);
                var volume=Component.literal(NuclearFuel.BATCH+" mB");
                if (source.fission()) {
                    int amount=batchHeat(fuel,source.minimum)/8/ReactorAccident.heatPerUnit(fuel.coolant);
                    if (amount>0) {
                        var coolant=Component.literal(amount+" mB");
                        cell(g,coolant,16,36,59,0x214e83);
                        cell(g,coolant,78,36,55,0x205453);
                    }
                } else if (fuel.cooling>0) {
                    cell(g,volume,36,36,36,0x214e83);
                    cell(g,Component.literal("200 mB"),128,36,38,0x205453);
                } else if (fuel.mix()) {
                    cell(g,volume,2,36,32,0x214e83);
                    cell(g,volume,38,36,32,0x214e83);
                }
                if (fuel.cooling==0) cell(g,volume,source.fission()?134:116,36,32,0x205453);
            }
            int top=header();
            g.fill(2,top,166,top+12,0xffb1b1b1);
            int x=free?24:74,w=free?70:46;
            if (!free) cell(g,text(source.nuclear()?"per_batch":source.geothermal() || fuel.burner!=null?"per_fluid":"per_item"),22,top+2,51,0x303030);
            cell(g,text("rated"),x,top+2,w,0x303030);
            cell(g,text("transfer"),x+w,top+2,w,0x303030);
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int y=row(tier)+4;
                if (!free) cell(g,Component.literal(Integer.toString(energy(fuel,tier))),22,y,51,0x205453);
                cell(g,Component.literal(Integer.toString(electric(fuel,tier))),x,y,w,0x823318);
                cell(g,Component.literal(Integer.toString(PowerStation.rate(source.line,tier))),x+w,y,w,0x205453);
            }
            var summary=source.fission()?grid("electric_mode").copy().append(" 7/8 · ").append(grid("coolant")).append(" 1/8"):note(fuel);
            fit(g,summary,2,footer(),164,0x205453);
            if (source.station()) fit(g,text("line",source.icon().getHoverName()),2,footer()+13,111,0x214e83);
        }

        private void drawSteam(GuiGraphics g,Fuel fuel) {
            boolean boiler=source.boiler();
            arrow.draw(g,84-arrow.getWidth()/2,13-arrow.getHeight()/2);
            cell(g,Component.literal(VOLUME+" mB"),23,9,48,0x214e83);
            cell(g,Component.literal(VOLUME+" mB"),97,boiler?9:3,48,0x205453);
            if (!boiler) cell(g,Component.literal(VOLUME*SteamCycle.YIELD+" FE"),97,14,48,0x823318);
            fit(g,exchange(fuel),2,27,164,0x823318);
            int top=header();
            g.fill(2,top,166,top+12,0xffb1b1b1);
            cell(g,source.fission()?grid("vapor").copy().append(" mB/t"):text(boiler?"steam_rate":"rated"),22,top+2,71,0x303030);
            cell(g,source.fission()?text("coolant_out"):text(boiler?"steam_out":"steam_in"),94,top+2,71,0x303030);
            for (int tier=source.minimum;tier<MachineGuide.TIERS.size();tier++) {
                int y=row(tier)+4;
                int heat=source.fission()?ReactorAccident.heatPerUnit(fuel.coolant):SteamCycle.HEAT;
                cell(g,Component.literal(Integer.toString(boiler?power(tier)/heat:power(tier))),22,y,71,0x823318);
                cell(g,Component.literal(Integer.toString(PowerTuning.gasRate(tier))),94,y,71,0x205453);
            }
            var summary=source.fission()?grid("steam_mode").copy().append(" · ").append(grid("coolant")).append(" 100%"):cycleHint();
            fit(g,summary,2,footer(),164,0x205453);
            fit(g,text("line",source.icon().getHoverName()),2,footer()+13,111,0x214e83);
        }

        @Override public void getTooltip(ITooltipBuilder tip,Fuel fuel,IRecipeSlotsView slots,double mx,double my) {
            if (fuel.steam()) {
                if (my>=footer()+11) {
                    if (mx<116) tip.add(text("line_help"));
                } else if (mx>=22 && (mx<146 || my>=24)) {
                    tip.add(exchange(fuel));
                    tip.add(cycleHint());
                    tip.add(source.fission()?detail():text(source.boiler()?"steam_boiler_note":"steam_turbine_note"));
                }
                return;
            }
            if (source.station() && my>=footer()+11) {
                if (mx<116) tip.add(text("line_help"));
            } else if (my>=header() && my<footer()-2 && mx>=22) {
                tip.add(text(source.renewable()?"power_environment":source.geothermal()?"heat_base":source.nuclear()?"nuclear_base":"power_base"));
                if (source.station()) tip.add(FactoryPlansScreen.upgradeHint(source.renewable()));
            } else if (my>=footer()-2 || my<header() && (source.nuclear()?my<14 || my>=34 || mx>=64 && mx<104:mx>=22)) {
                if (source.fission()) tip.add(note(fuel));
                tip.add(detail());
            }
        }
    }
}
