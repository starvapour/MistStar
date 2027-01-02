package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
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
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import static cn.miststar.IndustrialJeiAssembly.fit;
import static cn.miststar.IndustrialJeiAssembly.text;

final class IndustrialJei {
    private IndustrialJei() {}

    // 虚拟灌装记录另附成对的空容器与装料样品，标签配方仍沿用实际配方表
    private record Entry(ResourceLocation id,IndustrialRecipe recipe,List<ItemStack> before,List<ItemStack> after,
                         OreRecovery.Profile recovery,FluidStack secondary) {
        Entry(ResourceLocation id,IndustrialRecipe recipe,List<ItemStack> before,List<ItemStack> after) {
            this(id,recipe,before,after,OreRecovery.profile(recipe),recipe.secondaryFluid());
        }
        Entry(ResourceLocation id,IndustrialRecipe recipe) { this(id,recipe,List.of(),List.of()); }

        static Entry electrolysis() {
            var job=Electrolysis.JOB;
            var recipe=new IndustrialRecipe("electrolyzer",Machines.minimum("electrolyzer"),"",Ingredient.EMPTY,0,
                    Ingredient.EMPTY,0,ItemStack.EMPTY,ItemStack.EMPTY,job.consumed().copy(),job.produced().copy(),
                    false,-1,job.ticks());
            return new Entry(job.id(),recipe,List.of(),List.of(),null,new FluidStack(ReactorGases.oxygen(),Electrolysis.OXYGEN));
        }

        static Entry drilling(boolean gas) {
            var batch=new FluidStack(gas?ProcessFluids.get("natural_gas"):MineralFluids.OIL.source.get(),1000);
            var recipe=new IndustrialRecipe("pump",3,"drilling",gas?Ingredient.of(Wildlife.get("gas_sandstone")):Ingredient.EMPTY,
                    gas?1:0,Ingredient.EMPTY,0,ItemStack.EMPTY,ItemStack.EMPTY,gas?FluidStack.EMPTY:batch,batch,false,-1,20);
            return new Entry(Cocoon.id(gas?"jei/drilling/natural_gas":"jei/drilling/crude_oil"),recipe);
        }
    }

    private record Operation(String kind,String line,int minimum,int maximum,RecipeType<Entry> type) {
        Operation(String kind,String line,int minimum) {
            this(kind,line,minimum,MachineGuide.TIERS.size()-1,line);
        }

        Operation(String kind,String line,int minimum,int maximum,String category) {
            this(kind,line,minimum,maximum,new RecipeType<>(Cocoon.id(!line.isEmpty()?"factory/"+category:
                    (MachineGuide.BASIC.contains(kind)?"machine/industrial_":"machine/")+kind),Entry.class));
        }

        String controller(int tier) { return MachineGuide.TIERS.get(tier)+"_"+kind; }
        String icon() { return line.isEmpty()?controller(minimum):Factories.id(line,minimum); }
        Component machines(int tier) {
            var first=Machines.item(controller(Math.max(tier,minimum))).getDescription();
            if (maximum==MachineGuide.TIERS.size()-1) return text("machine",first);
            return text("machine_range",first,Machines.item(controller(maximum)).getDescription());
        }

        Component title() {
            switch (line) {
                case "fraction","lathe","vacuum","cryo","evaporation","micronizer","coating","lithography","annealing","deposition",
                        "distillation","cracking","compression","liquefaction","polymerization","drilling" -> {
                    return Component.translatable("atlas.miststar.factory_"+line);
                }
            }
            if (!line.isEmpty()) return Machines.item(icon()).getDescription();
            return MachineGuide.BASIC.contains(kind)?text(kind):Component.translatable("atlas.miststar.machine_"+kind);
        }
    }

    private static final Map<String,Operation> OPERATIONS=operations();

    private static Map<String,Operation> operations() {
        Map<String,Operation> operations=new LinkedHashMap<>();
        // 回磨合金和湿法筛分使用带时代门槛的工艺表，与基础配方分开索引
        operations.put("mill",new Operation("mill","",0));
        operations.put("sifter",new Operation("sifter","",3));
        for (String kind:MachineGuide.EXTRA) if (!kind.equals("assembler"))
            operations.put(kind,new Operation(kind,"",Machines.minimum(kind)));
        // 发电机按燃料或环境索引，由 GridPowerJei 创建对应工艺页
        for (var plan:Factories.PLANS) if (!plan.power()) {
            // JEI 按工艺页关联机器，能脉分选替换低档产量，须分开检索
            if (plan.id().equals("sorting")) {
                operations.put("sorting",new Operation(plan.kind(),plan.id(),plan.tier(),4,"sorting"));
                operations.put("sorting_vein",new Operation(plan.kind(),plan.id(),5,5,"sorting_vein"));
            } else operations.putIfAbsent(plan.id(),new Operation(plan.kind(),plan.id(),plan.tier()));
        }
        return operations;
    }

    private static String key(IndustrialRecipe recipe) {
        if (recipe.line().equals("sorting") && recipe.acceptsTier(5)) return "sorting_vein";
        return recipe.line().isEmpty()?recipe.kind():recipe.line();
    }

    // JEI 将侧栏的每台机器关联到整页。按配方实际起步档位分页，低档机既能出现在侧栏，也不会查出高档工艺。
    private static void pages(java.util.function.BiConsumer<String,Operation> register) {
        var tiers=new LinkedHashMap<String,java.util.SortedSet<Integer>>();
        OPERATIONS.forEach((key,op)->tiers.put(key,new java.util.TreeSet<>()));
        for (var holder:IndustrialRecipe.all(Minecraft.getInstance().level)) {
            var recipe=holder.value();
            var key=key(recipe);
            var op=OPERATIONS.get(key);
            if (op!=null && !recipe.isIncomplete()) tiers.get(key).add(Math.max(op.minimum,recipe.tier()));
        }
        tiers.get("pump").add(pumpTier(Fluids.WATER));
        for (String cold:ProcessFluids.COLD) tiers.get("pump").add(pumpTier(ProcessFluids.get(cold)));
        OPERATIONS.forEach((key,op)->{
            var levels=tiers.get(key);
            if (levels.isEmpty()) levels.add(op.minimum);
            for (int tier:levels) {
                var type=tier==levels.first()?op.type:new RecipeType<>(
                        op.type.getUid().withSuffix("/"+MachineGuide.TIERS.get(tier)),Entry.class);
                register.accept(key,new Operation(op.kind,op.line,tier,op.maximum,type));
            }
        });
    }

    static void categories(IRecipeCategoryRegistration registration,IGuiHelper gui) {
        registration.addRecipeCategories(new IndustrialJeiAssembly(gui));
        pages((key,op)->registration.addRecipeCategories(new Category(gui,op)));
    }

    static void catalysts(IRecipeCatalystRegistration registration) {
        for (int tier=2;tier<MachineGuide.TIERS.size();tier++)
            registration.addRecipeCatalysts(RecipeTypes.CRAFTING,Machines.item(MachineGuide.TIERS.get(tier)+"_assembler"));
        // 装配用途由各图纸的输入槽索引。注册为整个装配类别的催化剂会让专件命中全部图纸。
        pages((key,op)->{
            for (int tier=op.minimum;tier<=op.maximum;tier++) {
                if (!op.line.isEmpty())
                    registration.addRecipeCatalysts(op.type,Machines.item(Factories.id(op.line,tier)));
                registration.addRecipeCatalysts(op.type,Machines.item(op.controller(tier)));
            }
        });
    }

    static void recipes(IRecipeRegistration registration) {
        registration.addRecipes(IndustrialJeiAssembly.TYPE,Factories.PLANS);
        Map<String,List<Entry>> entries=new LinkedHashMap<>();
        for (var key:OPERATIONS.keySet()) entries.put(key,new ArrayList<>());
        for (var holder:IndustrialRecipe.all(Minecraft.getInstance().level)) {
            var recipe=holder.value();
            if (recipe.isIncomplete()) continue;
            var list=entries.get(key(recipe));
            if (list!=null) list.add(new Entry(holder.id(),recipe));
        }
        entries.get("electrolyzer").add(Entry.electrolysis());
        entries.get("drilling").add(Entry.drilling(false));
        entries.get("drilling").add(Entry.drilling(true));
        fluids(entries,"water",Fluids.WATER,true);
        fluids(entries,"lava",Fluids.LAVA,true);
        for (String key:MaterialPhases.MATERIALS) {
            fluids(entries,MaterialPhases.liquidId(key),MaterialPhases.liquid(key),MaterialPhases.existingLiquid(key));
            fluids(entries,key+"_vapor",MaterialPhases.vapor(key),false);
        }
        for (var gas:ReactorGases.fluids())
            fluids(entries,BuiltInRegistries.FLUID.getKey(gas).getPath(),gas,false);
        for (String key:ProcessFluids.OILS) fluids(entries,key,ProcessFluids.get(key),true);
        for (String key:ProcessFluids.COLD) fluids(entries,key,ProcessFluids.get(key),true);
        pages((key,op)->registration.addRecipes(op.type,entries.get(key).stream()
                .filter(entry->Math.max(OPERATIONS.get(key).minimum,entry.recipe.tier())==op.minimum).toList()));
    }

    // 抽液示例按无夹层泵体的绝热等级显示最低档位
    private static int pumpTier(Fluid fluid) {
        return ProcessFluids.accepts(fluid,2,false)?2:ProcessFluids.accepts(fluid,4,false)?4:5;
    }

    private static void fluids(Map<String,List<Entry>> entries,String name,Fluid fluid,boolean sourceBlock) {
        var batch=new FluidStack(fluid,1000);
        if (sourceBlock) {
            int tier=pumpTier(fluid);
            var pump=new IndustrialRecipe("pump",tier,"",Ingredient.EMPTY,0,Ingredient.EMPTY,0,ItemStack.EMPTY,ItemStack.EMPTY,
                    batch,batch,false,0,60);
            entries.get("pump").add(new Entry(Cocoon.id("jei/pump/"+name),pump));
        }
        // 通过容器的流体接口核对热介质、气罐和桶的双向转移
        var empty=new ArrayList<ItemStack>();
        var filled=new ArrayList<ItemStack>();
        if (!fluid.getFluidType().isLighterThanAir() && fluid.getBucket()!=Items.AIR)
            container(new ItemStack(Items.BUCKET),batch,empty,filled);
        if (fluid==ReactorGases.oxygen()) {
            container(new ItemStack(Machines.item("diving_chestplate")),batch,empty,filled);
            container(new ItemStack(Machines.item(Suit.TANK)),batch,empty,filled);
        }
        for (int tier=0;tier<PhaseTank.TIERS;tier++)
            container(new ItemStack(Machines.item(PhaseTank.tank(fluid.getFluidType().isLighterThanAir(),tier))),batch,empty,filled);
        if (fluid instanceof ProcessFluids.Cryogen && !ProcessFluids.accepts(fluid,4,false))
            container(PhaseTank.jacketedTank(),batch,empty,filled);
        for (int mode=0;mode<2;mode++) {
            boolean fill=mode==0;
            var before=fill?empty:filled;
            var after=fill?filled:empty;
            var transfer=new IndustrialRecipe("filler",2,"",Ingredient.of(before.getFirst()),1,Ingredient.EMPTY,0,
                    after.getFirst(),ItemStack.EMPTY,fill?batch:FluidStack.EMPTY,fill?FluidStack.EMPTY:batch,false,mode,40);
            entries.get("filler").add(new Entry(Cocoon.id("jei/filler/"+mode+"/"+name),transfer,before,after));
        }
    }

    private static void container(ItemStack sample,FluidStack batch,List<ItemStack> empty,List<ItemStack> filled) {
        var input=sample.copy();
        var port=sample.getCapability(Capabilities.FluidHandler.ITEM);
        if (port==null || port.fill(batch.copy(),IFluidHandler.FluidAction.EXECUTE)!=batch.getAmount()) return;
        var output=port.getContainer().copy();
        var reverse=output.copy().getCapability(Capabilities.FluidHandler.ITEM);
        if (reverse==null) return;
        var drained=reverse.drain(batch.getAmount(),IFluidHandler.FluidAction.EXECUTE);
        if (!FluidStack.matches(batch,drained) || !ItemStack.matches(input,reverse.getContainer())) return;
        empty.add(input);
        filled.add(output);
    }

    private static final class Category implements IRecipeCategory<Entry> {
        private final Operation operation;
        private final IDrawable icon,arrow;
        private final boolean minerals;

        Category(IGuiHelper gui,Operation operation) {
            this.operation=operation;
            minerals=OreRecovery.supports(operation.line);
            icon=gui.createDrawableItemStack(new ItemStack(Machines.item(operation.icon())));
            arrow=gui.getRecipeArrow();
        }

        @Override public RecipeType<Entry> getRecipeType() { return operation.type; }
        @Override public Component getTitle() { return operation.title(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public ResourceLocation getRegistryName(Entry entry) { return entry.id; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return minerals?112:80; }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Entry entry,IFocusGroup focuses) {
            if (!entry.recipe.line().isEmpty())
                IndustrialJeiAssembly.openButton(extras,entry.recipe.line(),entry.recipe.tier(),operation.maximum,65);
        }

        private static Component retained(IndustrialRecipe recipe) {
            if (recipe.line().equals("lithography")) return text("photomask");
            if (recipe.kind().equals("melter") && ReactorGases.isSteam(recipe.outputFluid())) return text("steam_coil");
            return text("kept");
        }

        private static Component lavaUse(IndustrialRecipe recipe) {
            return text(recipe.mode()==2?"lava_consumed":"lava");
        }

        private static Component amount(FluidStack stack) {
            return stack.getHoverName().copy().append(" "+stack.getAmount()+" mB");
        }

        private static void fluid(IRecipeSlotBuilder slot,FluidStack stack) {
            slot.setStandardSlotBackground();
            if (stack.getFluid() instanceof MaterialVapor) IndustrialJeiGas.add(slot,stack);
            else slot.setFluidRenderer(stack.getAmount(),false,16,16)
                    .addFluidStack(stack.getFluid(),stack.getAmount(),stack.getComponentsPatch());
        }

        private static List<ItemStack> samples(Ingredient ingredient,int count) {
            return Arrays.stream(ingredient.getItems()).map(stack->stack.copyWithCount(count)).toList();
        }

        private static void companions(ITooltipBuilder tooltip,Entry entry) {
            if (entry.recipe.tier()<4) tooltip.add(text("plugin_core"));
            tooltip.add(text("companion_help"));
            for (var stack:entry.recovery.companions()) tooltip.add(stack.getHoverName());
        }

        private Component fortuneLabel(boolean help) {
            return text("fortune"+(operation.maximum==4?"_super":"")+(help?"_help":""));
        }

        private void fortune(ITooltipBuilder tooltip,Entry entry) {
            if (entry.recovery.dustChance()>0) tooltip.add(text("extra_roll",entry.recovery.dustChance()));
            if (entry.recipe.tier()<4) tooltip.add(text("plugin_core"));
            if (entry.recovery.ore()) tooltip.add(fortuneLabel(false));
            tooltip.add(fortuneLabel(true));
        }

        // 捕集器只在能抽取伴生矿的配方里作为工具出现，逐格列出全部候选供反查
        private void recovery(IRecipeLayoutBuilder layout,Entry entry) {
            var collector=layout.addSlot(RecipeIngredientRole.CATALYST,3,94).setStandardSlotBackground()
                    .setSlotName("collector").addRichTooltipCallback((view,tip)->companions(tip,entry));
            for (int tier=4;tier<=operation.maximum;tier++) collector.addItemStack(new ItemStack(Machines.item(Factories.id("catch",tier))));
            var choices=entry.recovery.companions();
            int left=126-(choices.size()-1)*21/2;
            for (int i=0;i<choices.size();i++) {
                layout.addOutputSlot(left+i*21,94).setStandardSlotBackground().setSlotName("companion"+i)
                        .addItemStack(choices.get(i).copy()).addRichTooltipCallback((view,tip)->companions(tip,entry));
            }
            if (entry.recovery.ore()) {
                var index=layout.addInvisibleIngredients(RecipeIngredientRole.CATALYST);
                for (int tier=4;tier<=operation.maximum;tier++)
                    index.addIngredient(VanillaTypes.ITEM_STACK,new ItemStack(Machines.item(Factories.id("enrich",tier))));
            }
        }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Entry entry,IFocusGroup focuses) {
            var recipe=entry.recipe;
            var lava=recipe.lavaInput();
            int inputs=recipe.getIngredients().size()+(recipe.inputFluid().isEmpty()?0:1)+(lava.isEmpty()?0:1);
            int outputs=(recipe.output().isEmpty()?0:1)+(recipe.byproduct().isEmpty()?0:1)
                    +(recipe.bark().isEmpty()?0:1)+(recipe.outputFluid().isEmpty()?0:1)+(entry.secondary.isEmpty()?0:1);
            int x=26-(inputs-1)*11;
            IRecipeSlotBuilder paired=null;
            if (recipe.firstCount()>0) {
                var slot=layout.addSlot(recipe.mold()?RecipeIngredientRole.CATALYST:RecipeIngredientRole.INPUT,x,5)
                        .setStandardSlotBackground();
                if (entry.before.isEmpty()) slot.addItemStacks(samples(recipe.first(),recipe.firstCount()));
                else paired=slot.addItemStacks(entry.before);
                if (recipe.mold()) slot.addRichTooltipCallback((view,tip)->tip.add(retained(recipe)));
                if (recipe.line().equals("drilling")) slot.addRichTooltipCallback((view,tip)->tip.add(text("gas_well")));
                x+=22;
            }
            if (recipe.secondCount()>0) {
                layout.addInputSlot(x,5).setStandardSlotBackground().addItemStacks(samples(recipe.second(),recipe.secondCount()));
                x+=22;
            }
            if (!recipe.inputFluid().isEmpty()) {
                fluid(layout.addInputSlot(x,5),recipe.inputFluid());
                x+=22;
            }
            if (!lava.isEmpty()) {
                var slot=layout.addInputSlot(x,5);
                fluid(slot,lava);
                slot.addRichTooltipCallback((view,tip)->tip.add(lavaUse(recipe)));
            }
            int gap=outputs==4?18:22;
            x=outputs==4?97:127-(outputs-1)*11;
            if (!recipe.output().isEmpty()) {
                var out=layout.addOutputSlot(x,5);
                if (outputs==1) out.setOutputSlotBackground();
                else out.setStandardSlotBackground();
                if (paired==null) out.addItemStack(recipe.output().copy());
                else layout.createFocusLink(paired,out.addItemStacks(entry.after));
                if (entry.recovery!=null) out.addRichTooltipCallback((view,tip)->fortune(tip,entry));
                x+=gap;
            }
            if (entry.recovery!=null) recovery(layout,entry);
            for (var secondary:List.of(recipe.byproduct(),recipe.bark())) if (!secondary.isEmpty()) {
                layout.addOutputSlot(x,5).setStandardSlotBackground().addItemStack(secondary.copy())
                        .addRichTooltipCallback((view,tip)->tip.add(text("byproduct")));
                x+=gap;
            }
            if (!recipe.outputFluid().isEmpty()) {
                if (outputs==2 && !entry.secondary.isEmpty()) {
                    x=99;
                    gap=42;
                }
                fluid(layout.addOutputSlot(x,5),recipe.outputFluid());
                if (!entry.secondary.isEmpty()) {
                    fluid(layout.addOutputSlot(x+gap,5),entry.secondary);
                    IndustrialJeiGas.alias(layout,RecipeIngredientRole.OUTPUT,entry.secondary);
                }
            }
            IndustrialJeiGas.alias(layout,RecipeIngredientRole.INPUT,recipe.inputFluid());
            IndustrialJeiGas.alias(layout,RecipeIngredientRole.OUTPUT,recipe.outputFluid());
        }

        @Override public void draw(Entry entry,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            var r=entry.recipe;
            arrow.draw(g,84-arrow.getWidth()/2,13-arrow.getHeight()/2);
            if (r.kind().equals("pump")) fit(g,text(r.firstCount()>0?"gas_layer":"source"),2,28,79,0x214e83);
            else if (r.kind().equals("rock_former"))
                fit(g,amount(r.inputFluid()).copy().append(" + ").append(amount(r.lavaInput())),2,28,164,0x214e83);
            else if (!r.inputFluid().isEmpty()) fit(g,text("input",r.inputFluid().getAmount()),2,28,79,0x214e83);
            else if (r.kind().equals("freezer") && r.mode()>=0)
                fit(g,Component.translatable("machine.miststar.mode."+r.mode()),2,28,164,0x214e83);
            if (!entry.secondary.isEmpty()) {
                fit(g,Component.literal(r.outputFluid().getAmount()+" mB"),89,28,36,0x205453);
                fit(g,Component.literal(entry.secondary.getAmount()+" mB"),131,28,36,0x205453);
            } else if (!r.outputFluid().isEmpty()) fit(g,text("output",r.outputFluid().getAmount()),87,28,79,0x205453);
            else if (!r.byproduct().isEmpty() || !r.bark().isEmpty()) fit(g,text("byproduct"),116,28,50,0x205453);
            fit(g,text("duration",r.ticks()),2,41,79,0x303030);
            int step=IndustrialWork.stepCost(r,16);
            fit(g,text("cost",step*r.ticks()),87,41,79,0x303030);
            fit(g,operation.machines(r.tier()),2,54,164,0x205453);
            Component detail=null;
            if (step>16) detail=Component.translatable("stats.miststar.lava_draw",step);
            else if (r.line().equals("cryo") && !r.inputFluid().isEmpty())
                detail=Component.translatable("machine.miststar.mode."+r.mode());
            else if (!r.line().isEmpty()) detail=text("line",Machines.item(Factories.id(r.line(),r.tier())).getDescription());
            else if (r.mold()) detail=retained(r);
            else if (r.kind().equals("rock_former")) detail=lavaUse(r);
            else if (r.kind().equals("filler")) detail=text(r.mode()==0?"fill":"empty");
            else if (r.kind().equals("electrolyzer")) detail=Component.translatable("machine.miststar.electrolyzer_ports");
            if (detail!=null) fit(g,detail,2,67,r.line().isEmpty()?164:111,0x214e83);
            if (entry.recovery!=null) {
                int chance=entry.recovery.dustChance();
                fit(g,entry.recovery.ore()?fortuneLabel(false):text("raw"),2,81,chance>0?103:164,0x205453);
                if (chance>0) fit(g,text("extra_chance",chance),108,81,58,0x214e83);
                fit(g,text("companion"),24,98,77,0x205453);
            }
        }

        @Override public void getTooltip(ITooltipBuilder tooltip,Entry entry,IRecipeSlotsView slots,double mx,double my) {
            var recipe=entry.recipe;
            if (entry.recovery!=null && my>=92) {
                if (mx>=23 && mx<103) companions(tooltip,entry);
            } else if (entry.recovery!=null && my>=79) fortune(tooltip,entry);
            else if (my>=39 && my<53) {
                tooltip.add(text(recipe.line().equals("drilling")?"drill_steps":"base"));
                if (recipe.tier()<2) tooltip.add(Component.translatable("jei.miststar.machine.manual"));
            } else if (my>=53 && my<65 && operation.maximum<MachineGuide.TIERS.size()-1) {
                tooltip.add(operation.machines(recipe.tier()));
            } else if (my>=65 && (recipe.line().isEmpty() || mx<116)) {
                if (!recipe.line().isEmpty()) {
                    tooltip.add(text("line_help"));
                    if (recipe.tier()<4) {
                        tooltip.add(text("plugin_core"));
                        tooltip.add(text("plugin_upgrade"));
                    }
                } else if (recipe.kind().equals("filler")) tooltip.add(text("containers"));
            }
        }
    }
}
