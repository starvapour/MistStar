package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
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
import net.minecraft.world.item.ItemStack;

final class IndustrialJeiAssembly implements IRecipeCategory<Factories.Plan> {
    static final RecipeType<Factories.Plan> TYPE=new RecipeType<>(Cocoon.id("machine/assembly"),Factories.Plan.class);
    static final List<String> OPTIONS=List.of("drive","return","catch");
    private final IDrawable icon;

    IndustrialJeiAssembly(IGuiHelper gui) { icon=gui.createDrawableItemStack(part("bed",1)); }

    static Component text(String key,Object... args) {
        return Component.translatable("jei.miststar.industry."+key,args);
    }

    private static ItemStack part(String id,int count) { return new ItemStack(Machines.item("factory_"+id),count); }
    private static List<Factories.Plan> layouts(Factories.Plan plan) {
        return Factories.PLANS.stream().filter(p->p.id().equals(plan.id())).toList();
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
        if (plan.tier()<5) {
            tooltip.add(text("plugin_core"));
            tooltip.add(text("plugin_upgrade"));
        } else tooltip.add(text("machine",Machines.item(plan.core(false)).getDescription()));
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

    static void openButton(IRecipeExtrasBuilder extras,String line,int tier,int y) {
        extras.addButton(50,14,()->FactoryPlansScreen.open(Minecraft.getInstance().screen,line,tier,false))
                .setPosition(116,y).setMessage(text("open_plan")).setTooltip(text("guide"));
    }

    @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Factories.Plan plan,IFocusGroup focuses) {
        extras.addButton(164,14,()->FactoryPlansScreen.open(Minecraft.getInstance().screen,plan))
                .setPosition(2,84).setMessage(text("guide")).setTooltip(text("guide_help"));
    }

    @Override public void setRecipe(IRecipeLayoutBuilder layout,Factories.Plan plan,IFocusGroup focuses) {
        // 结构本身没有成品格，按每套实装布局统计专件、各层底座和可选插槽
        Map<String,Integer> counts=new LinkedHashMap<>();
        for (var cell:plan.members()) counts.merge(cell.part(),1,Integer::sum);
        var controllers=MachineGuide.TIERS.stream().skip(plan.tier())
                .map(tier->new ItemStack(Machines.item(tier+"_"+plan.kind()))).toList();
        layout.addSlot(RecipeIngredientRole.CATALYST,4,17).setStandardSlotBackground()
                .addItemStacks(controllers)
                .addRichTooltipCallback((slot,tip)->{
                    tip.add(text("installed"));
                    if (plan.power()) tip.add(FactoryPlansScreen.powerHint(plan.id()));
                    upgrades(tip,plan);
                });
        int x=32;
        for (var part:counts.entrySet()) {
            layout.addInputSlot(x,17).setStandardSlotBackground().addItemStack(part(part.getKey(),part.getValue()))
                    .addRichTooltipCallback((slot,tip)->tip.add(text("installed")));
            x+=26;
        }
        if (!plan.sockets().isEmpty()) for (int i=0;i<OPTIONS.size();i++)
            layout.addSlot(RecipeIngredientRole.CATALYST,103+i*22,41).setStandardSlotBackground()
                    .addItemStack(part(OPTIONS.get(i),1))
                    .addRichTooltipCallback((slot,tip)->upgrades(tip,plan));
    }

    @Override public void draw(Factories.Plan plan,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
        var alternatives=layouts(plan);
        var name=part(plan.id(),1).getHoverName();
        var heading=alternatives.size()>1?text("layout",name,alternatives.indexOf(plan)+1,alternatives.size()):name;
        fit(g,heading,2,2,164,0x205453);
        if (!plan.sockets().isEmpty()) fit(g,text("sockets",plan.sockets().size()),2,45,95,0x214e83);
        fit(g,text("machine",Machines.item(plan.core(false)).getDescription()),2,61,164,0x303030);
        fit(g,text("plugin_slots",plan.tier()>4?"–":plan.unlocked(4),plan.unlocked(5)),2,74,164,0x205453);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip,Factories.Plan plan,IRecipeSlotsView slots,double mx,double my) {
        if (my>=72 && my<84) upgrades(tooltip,plan);
        else if (my<14 && plan.power()) tooltip.add(FactoryPlansScreen.powerDetail(plan.id()));
    }
}
