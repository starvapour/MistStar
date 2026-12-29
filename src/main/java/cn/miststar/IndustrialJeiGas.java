package cn.miststar;

import java.util.List;
import java.util.stream.Stream;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.registration.IModIngredientRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

// JEI 的流体索引只收液体源方块。气相继续使用罐内的实际成分和体积，不伪装成可抽取的源块
@JeiPlugin
public final class IndustrialJeiGas implements IModPlugin, IIngredientHelper<IndustrialJeiGas.Vapor>,
        IIngredientRenderer<IndustrialJeiGas.Vapor> {
    record Vapor(FluidStack stack) {}
    static final IIngredientType<Vapor> TYPE=()->Vapor.class;

    static void add(IRecipeSlotBuilder slot,FluidStack stack) {
        slot.addIngredient(TYPE,new Vapor(stack.copy()));
    }

    // 同一份气体只显示一次，另为 Mek 原生化学品建反查索引
    static void alias(IRecipeLayoutBuilder layout,RecipeIngredientRole role,FluidStack stack) {
        if (!Conduits.MEK || stack.isEmpty() || !stack.isComponentsPatchEmpty()) return;
        if (ReactorGases.isSteam(stack)) Mek.index(layout,role,stack.getAmount(),"steam");
        else if (stack.is(ReactorGases.hydrogen())) Mek.index(layout,role,stack.getAmount(),"hydrogen");
        else if (stack.is(ReactorGases.oxygen())) Mek.index(layout,role,stack.getAmount(),"oxygen");
    }

    private static final class Mek {
        static void index(IRecipeLayoutBuilder layout,RecipeIngredientRole role,int amount,String key) {
            var id=ResourceLocation.fromNamespaceAndPath("mekanism",key);
            if (mekanism.client.recipe_viewer.jei.MekanismJEI.shouldLoad())
                mekanism.api.MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).ifPresent(chemical->
                        layout.addInvisibleIngredients(role).addIngredient(
                                mekanism.client.recipe_viewer.jei.MekanismJEI.TYPE_CHEMICAL,
                                new mekanism.api.chemical.ChemicalStack(chemical,amount)));
            if (key.equals("steam")) BuiltInRegistries.FLUID.getOptional(id).ifPresent(fluid->
                    layout.addInvisibleIngredients(role).addFluidStack(fluid,amount));
        }
    }

    @Override public ResourceLocation getPluginUid() { return Cocoon.id("industrial_vapor"); }
    @Override public void registerIngredients(IModIngredientRegistration registration) {
        var gases=Stream.concat(MaterialPhases.MATERIALS.stream().map(key->MaterialPhases.vapor(key)),
                ReactorGases.fluids().stream()).map(fluid->new Vapor(new FluidStack(fluid,1000))).toList();
        registration.register(TYPE,gases,this,this,FluidStack.CODEC.xmap(Vapor::new,Vapor::stack));
    }

    @Override public IIngredientType<Vapor> getIngredientType() { return TYPE; }
    @Override public boolean isValidIngredient(Vapor gas) {
        return !gas.stack.isEmpty() && gas.stack.getFluid() instanceof MaterialVapor;
    }
    @Override public String getDisplayName(Vapor gas) { return gas.stack.getHoverName().getString(); }
    @Override public String getUniqueId(Vapor gas,UidContext context) { return getResourceLocation(gas).toString(); }
    @Override public ResourceLocation getResourceLocation(Vapor gas) { return BuiltInRegistries.FLUID.getKey(gas.stack.getFluid()); }
    @Override public String getErrorInfo(Vapor gas) { return String.valueOf(gas); }
    @Override public long getAmount(Vapor gas) { return gas.stack.getAmount(); }
    @Override public Vapor copyIngredient(Vapor gas) { return new Vapor(gas.stack.copy()); }
    @Override public Vapor copyWithAmount(Vapor gas,long amount) {
        return new Vapor(gas.stack.copyWithAmount(Math.clamp(amount,0,Integer.MAX_VALUE)));
    }

    @Override public void render(GuiGraphics g,Vapor gas) {
        var style=IClientFluidTypeExtensions.of(gas.stack.getFluid());
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(style.getStillTexture(gas.stack));
        int rgb=style.getTintColor(gas.stack);
        g.blit(0,0,0,16,16,sprite,((rgb>>16)&255)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f,1);
    }
    @Override public List<Component> getTooltip(Vapor gas,TooltipFlag flag) {
        return List.of(gas.stack.getHoverName(),Component.literal(gas.stack.getAmount()+" mB").withColor(0x76c6dd));
    }
}
