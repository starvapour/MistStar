package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class PipeAssemblerJei implements IModPlugin {
    private record Job(int tier,int mask,boolean split,List<ItemStack> singles,ItemStack bundle) {
        String name() { return split?"split":"assemble"; }
        int minimum() { return tier==6?2:tier; }
    }
    private static final RecipeType<Job> TYPE=new RecipeType<>(Cocoon.id("machine/pipe_assembler"),Job.class);

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("pipe_assembler"); }

    // 只区分通道组合，管壁、速率和端口设置不影响配方索引
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        var subtypes=new ISubtypeInterpreter<ItemStack>() {
            @Override public Object getSubtypeData(ItemStack stack,UidContext context) { return BundleParts.mask(stack); }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack,UidContext context) {
                return Integer.toString(BundleParts.mask(stack));
            }
        };
        for (int tier=0;tier<7;tier++)
            registration.registerSubtypeInterpreter(Conduits.pipe(Conduits.Kind.BUNDLE,tier).asItem(),subtypes);
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        var icon=new ItemStack(Machines.item("super_pipe_assembler"));
        registration.addRecipeCategories(new Category(gui.createDrawableItemStack(icon),gui.getRecipeArrow()));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(TYPE,Machines.item("vein_pipe_assembler"));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var jobs=new ArrayList<Job>();
        for (int tier=0;tier<7;tier++) for (int mask=3;mask<32;mask++) {
            if (Integer.bitCount(mask)<2) continue;
            var singles=new ArrayList<ItemStack>();
            for (var kind:BundleParts.KINDS) if ((mask&(1<<kind.ordinal()))!=0)
                singles.add(new ItemStack(Conduits.pipe(kind,tier)));
            var bundle=BundleParts.combine(singles);
            if (bundle.isEmpty()) continue;
            jobs.add(new Job(tier,mask,false,singles,bundle));
            jobs.add(new Job(tier,mask,true,BundleParts.split(bundle),bundle));
        }
        registration.addRecipes(TYPE,jobs);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(PipeAssemblerScreen.class,new IGuiContainerHandler<PipeAssemblerScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(PipeAssemblerScreen screen) { return screen.portAreas(); }
        });
    }

    private record Category(IDrawable icon,IDrawable arrow) implements IRecipeCategory<Job> {
        @Override public RecipeType<Job> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return PipeAssembler.label("title"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 160; }
        @Override public int getHeight() { return 46; }
        @Override public ResourceLocation getRegistryName(Job job) {
            return Cocoon.id("jei/pipe_assembler/"+job.name()+"/"+job.tier+"/"+job.mask);
        }

        @Override public void setRecipe(IRecipeLayoutBuilder layout,Job job,IFocusGroup focuses) {
            if (job.minimum()<5) {
                var tools=layout.addInvisibleIngredients(RecipeIngredientRole.CATALYST);
                for (int tier=job.minimum();tier<5;tier++)
                    tools.addIngredient(VanillaTypes.ITEM_STACK,new ItemStack(Machines.item(MachineGuide.TIERS.get(tier)+"_pipe_assembler")));
            }
            var single=job.split?layout.addInputSlot(3,14):layout.addOutputSlot(141,14);
            single.setStandardSlotBackground().addItemStack(job.bundle);
            for (int i=0;i<job.singles.size();i++) {
                int x=job.split?61+20*i:3+20*(5-job.singles.size()+i);
                var slot=job.split?layout.addOutputSlot(x,14):layout.addInputSlot(x,14);
                slot.setStandardSlotBackground().addItemStack(job.singles.get(i));
            }
        }

        @Override public void draw(Job job,IRecipeSlotsView slots,GuiGraphics g,double mx,double my) {
            arrow.draw(g,job.split?27:109,14);
            IndustrialJeiAssembly.fit(g,PipeAssembler.label(job.name()),3,1,154,0xff374f5e);
            var minimum=Machines.item(PipeAssembler.ids().get(job.minimum()));
            IndustrialJeiAssembly.fit(g,PipeAssembler.label("minimum",minimum.getDescription()),3,35,154,0xff374f5e);
        }
    }
}
