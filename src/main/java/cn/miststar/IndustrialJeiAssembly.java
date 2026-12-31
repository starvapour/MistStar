package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

final class IndustrialJeiAssembly implements IRecipeCategory<Factories.Plan> {
    static final RecipeType<Factories.Plan> TYPE=new RecipeType<>(Cocoon.id("machine/assembly"),Factories.Plan.class);
    private static final List<String> OPTIONS=List.of("drive","return","catch","enrich");
    private final IDrawable icon;

    IndustrialJeiAssembly(IGuiHelper gui) { icon=gui.createDrawableItemStack(part("bed",4,1)); }

    static Component text(String key,Object... args) {
        return Component.translatable("jei.miststar.industry."+key,args);
    }

    private static ItemStack part(String id,int tier,int count) {
        return new ItemStack(Machines.item(Factories.id(id,tier)),count);
    }

    private static List<ItemStack> variants(String id,int first,int count,int focus) {
        if (focus==6) return List.of(part(id,6,count));
        int size=focus<0?7:6;
        var stacks=new ArrayList<ItemStack>(size);
        for (int i=0;i<size;i++) stacks.add(part(id,(first+i)%size,count));
        return stacks;
    }

    private static int tier(ItemStack stack) {
        return ((Machines.Housing)((BlockItem)stack.getItem()).getBlock()).tier;
    }
    private static List<Factories.Plan> layouts(Factories.Plan plan) {
        return Factories.PLANS.stream().filter(p->p.id().equals(plan.id())).toList();
    }

    private static int optionCount(Factories.Plan plan) {
        return plan.supportsFortune()?OPTIONS.size():OPTIONS.size()-1;
    }

    @Override public ResourceLocation getRegistryName(Factories.Plan plan) {
        return Cocoon.id("assembly/"+plan.id()+"_"+(layouts(plan).indexOf(plan)+1));
    }

    @Override public RecipeType<Factories.Plan> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return text("assembly"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 168; }
    @Override public int getHeight() { return 98; }

    private static void upgrades(ITooltipBuilder tooltip,Factories.Plan plan) {
        tooltip.add(text("plugin_core"));
        tooltip.add(text("plugin_upgrade"));
        tooltip.add(Component.translatable("factory.miststar.plan.module_match"));
        if (plan.power()) tooltip.add(FactoryPlansScreen.upgradeHint(plan));
    }

    static void fit(GuiGraphics g,Component label,int x,int y,int max,int color) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(1f,(float)max/Math.max(1,font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x,y+(1-scale)*4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,label,0,0,color,false);
        g.pose().popPose();
    }

    static void openButton(IRecipeExtrasBuilder extras,String line,int tier,int maximum,int y) {
        extras.addButton(50,14,()->FactoryPlansScreen.openRecipe(Minecraft.getInstance().screen,line,tier,maximum))
                .setPosition(116,y).setMessage(text("open_plan")).setTooltip(text("guide"));
    }

    private static int focused(Factories.Plan plan,IFocusGroup focuses) {
        int grade=-1;
        for (var focus:focuses.getItemStackFocuses().toList()) {
            var stack=focus.getTypedValue().getIngredient();
            if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof Machines.Housing h)) continue;
            if (stack.is(Machines.item(plan.core(h.tier))) || plan.members().stream()
                    .anyMatch(cell->stack.is(Machines.item(Factories.id(cell.part(),h.tier))))) return h.tier;
            if (h instanceof Factories.Module m && m.option())
                grade=m.ice?6:Math.max(4,plan.tier());
        }
        return grade;
    }

    @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Factories.Plan plan,IFocusGroup focuses) {
        int focus=focused(plan,focuses);
        int grade=focus<0?plan.tier():focus;
        extras.addButton(164,14,()->FactoryPlansScreen.open(Minecraft.getInstance().screen,plan,grade))
                .setPosition(2,84).setMessage(text("guide")).setTooltip(text("guide_help"));
    }

    @Override public void setRecipe(IRecipeLayoutBuilder layout,Factories.Plan plan,IFocusGroup focuses) {
        // 结构本身没有成品格，按每套实装布局统计专件、各层底座和可选插槽
        Map<String,Integer> counts=new LinkedHashMap<>();
        for (var cell:plan.members()) counts.merge(cell.part(),1,Integer::sum);
        // 无查询条件时整机和模块同步轮换。选中了非冰部件时允许各代非冰模块独立轮换。
        int focus=focused(plan,focuses);
        var required=new ArrayList<IRecipeSlotBuilder>();
        required.add(layout.addSlot(RecipeIngredientRole.CATALYST,4,17).setStandardSlotBackground().setSlotName("core")
                .addItemStacks(variants("@"+plan.kind(),plan.tier(),1,focus))
                .addRichTooltipCallback((slot,tip)->{
                    tip.add(text("installed"));
                    if (plan.power()) tip.add(FactoryPlansScreen.powerHint(plan.id()));
                    upgrades(tip,plan);
                }));
        int x=28;
        for (var part:counts.entrySet()) {
            // 镜阵需要多组底座。每格都是真实可堆叠的数量，同一种部件的各组一起切换材质。
            int limit=Machines.item(Factories.id(part.getKey(),plan.tier())).getDefaultMaxStackSize();
            for (int left=part.getValue();left>0;left-=limit) {
                required.add(layout.addInputSlot(x,17).setStandardSlotBackground()
                        .addItemStacks(variants(part.getKey(),plan.tier(),Math.min(left,limit),focus))
                        .addRichTooltipCallback((slot,tip)->tip.add(text("installed"))));
                x+=23;
            }
        }
        int count=optionCount(plan);
        if (!plan.sockets().isEmpty()) for (int i=0;i<count;i++) {
            String part=OPTIONS.get(i);
            var option=layout.addSlot(RecipeIngredientRole.CATALYST,147-(count-1-i)*22,41).setStandardSlotBackground()
                    .addItemStacks(variants(part,focus<0?plan.tier():4,1,focus))
                    .addRichTooltipCallback((slot,tip)->{
                        if (part.equals("enrich")) {
                            tip.add(text("fortune"));
                            tip.add(text("fortune_help"));
                        } else if (part.equals("catch") && plan.supportsFortune())
                            tip.add(Component.translatable("factory.miststar.plan.collector_help"));
                        upgrades(tip,plan);
                    });
            if (focus<0) required.add(option);
        }
        layout.createFocusLink(required);
    }

    @Override public void draw(Factories.Plan plan,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
        var alternatives=layouts(plan);
        int grade=slots.findSlotByName("core").flatMap(s->s.getDisplayedItemStack())
                .map(IndustrialJeiAssembly::tier).orElse(plan.tier());
        var name=part(plan.id(),grade,1).getHoverName();
        var heading=alternatives.size()>1?text("layout",name,alternatives.indexOf(plan)+1,alternatives.size()):name;
        fit(g,heading,2,2,164,0x205453);
        if (!plan.sockets().isEmpty()) fit(g,text("sockets",plan.sockets().size()),2,45,161-optionCount(plan)*22,0x214e83);
        var minimum=Machines.item(plan.core(plan.tier())).getDescription();
        var note=grade==6?Component.translatable("factory.miststar.plan.frozen"):grade<plan.tier()
                ?Component.translatable("factory.miststar.plan.display",minimum):text("machine",minimum);
        fit(g,note,2,61,164,0x303030);
        fit(g,text("plugin_slots",plan.unlocked(4),plan.unlocked(5)),2,74,164,0x205453);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip,Factories.Plan plan,IRecipeSlotsView slots,double mx,double my) {
        if (my>=72 && my<84) upgrades(tooltip,plan);
        else if (my<14 && plan.power()) tooltip.add(FactoryPlansScreen.powerDetail(plan.id()));
    }
}
