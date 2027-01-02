package cn.miststar;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

final class MachineJei {
    private MachineJei() {}

    private record Operation(String kind, RecipeType<RecipeHolder<MachineRecipe>> type) {
        Operation(String kind) {
            this(kind, RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("miststar", "machine/" + kind)));
        }
    }

    private static final List<Operation> OPERATIONS = MachineGuide.BASIC.stream()
            .filter(kind -> !kind.equals("kiln")).map(Operation::new).toList();

    static void categories(IRecipeCategoryRegistration registration, IGuiHelper gui) {
        for (var operation : OPERATIONS) registration.addRecipeCategories(new Category(gui, operation));
        IndustrialJei.categories(registration, gui);
    }

    static void recipes(IRecipeRegistration registration) {
        // 保留配方 ID，成品相同的不同配比各占一条
        var all = MachineRecipe.all(Minecraft.getInstance().level);
        for (var operation : OPERATIONS) {
            registration.addRecipes(operation.type, all.stream()
                    .filter(holder -> holder.value().kind().equals(operation.kind) && !holder.value().isIncomplete())
                    .toList());
        }
        IndustrialJei.recipes(registration);
    }

    static void catalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(RecipeTypes.CRAFTING, MetalTable.ITEM.get());
        for (String tier : MachineGuide.TIERS) {
            registration.addRecipeCatalysts(RecipeTypes.SMELTING, Machines.item(tier + "_kiln"));
            for (var operation : OPERATIONS) {
                if (operation.kind.equals("freezer") && (tier.equals("wood") || tier.equals("stone"))) continue;
                registration.addRecipeCatalysts(operation.type, Machines.item(tier + "_" + operation.kind));
            }
        }
        IndustrialJei.catalysts(registration);
    }

    static void handlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(MachineScreen.class, new AlloyMark());
        registration.addGhostIngredientHandler(LogisticsDriverScreen.class,new DriverMarks());
        registration.addGhostIngredientHandler(StorageScreen.class,new WarehouseCraft());
        ports(registration, MachineScreen.class);
        ports(registration, AssemblerScreen.class);
        ports(registration, GridPowerScreen.class);
        ports(registration, LogisticsDriverScreen.class);
        ports(registration, ComputeServerScreen.class);
        ports(registration, RocketScreen.class);
    }

    private static final class WarehouseCraft implements IGhostIngredientHandler<StorageScreen> {
        @Override public <I> List<Target<I>> getTargetsTyped(StorageScreen screen, ITypedIngredient<I> ingredient,
                                                              boolean doStart) {
            if (!(ingredient.getIngredient() instanceof ItemStack item) || item.isEmpty() || !screen.canRequestCraft())
                return List.of();
            return List.of(new Target<I>() {
                @Override public Rect2i getArea() { return screen.craftArea(); }
                @Override public void accept(I value) {
                    if (value instanceof ItemStack stack && !stack.isEmpty() && screen.canRequestCraft())
                        screen.getMenu().requestCraft(stack.copyWithCount(1));
                }
            });
        }
        @Override public void onComplete() {}
    }

    private static final class DriverMarks implements IGhostIngredientHandler<LogisticsDriverScreen> {
        private static DriverFilter.Mark mark(Object value) {
            if (value instanceof ItemStack stack) return DriverFilter.item(stack);
            if (value instanceof FluidStack fluid) return DriverFilter.fluid(fluid);
            if (value instanceof IndustrialJeiGas.Vapor gas) return DriverFilter.fluid(gas.stack());
            return Conduits.MEK?DriverFilter.chemical(value):null;
        }

        @Override public <I> List<Target<I>> getTargetsTyped(LogisticsDriverScreen screen, ITypedIngredient<I> ingredient,
                                                            boolean doStart) {
            if (mark(ingredient.getIngredient())==null) return List.of();
            var targets=new ArrayList<Target<I>>(LogisticsDriverScreen.FILTERS);
            for(int i=0;i<LogisticsDriverScreen.FILTERS;i++) {
                int index=i;
                targets.add(new Target<I>() {
                    @Override public Rect2i getArea() { return screen.filterArea(index); }
                    @Override public void accept(I value) {
                        var mark=mark(value);
                        if (mark!=null && Minecraft.getInstance().screen==screen)
                            screen.getMenu().ghost(index,mark);
                    }
                });
            }
            return targets;
        }
        @Override public void onComplete() {}
    }

    private static <S extends MachinePanel<?>> void ports(IGuiHandlerRegistration registration, Class<S> type) {
        registration.addGuiContainerHandler(type, new IGuiContainerHandler<S>() {
            @Override public List<Rect2i> getGuiExtraAreas(S screen) { return screen.portAreas(); }
        });
    }

    private static final class AlloyMark implements IGhostIngredientHandler<MachineScreen> {
        @Override public <I> List<Target<I>> getTargetsTyped(MachineScreen screen, ITypedIngredient<I> ingredient,
                                                             boolean doStart) {
            if (!(ingredient.getIngredient() instanceof ItemStack sample) || !screen.canMark(sample)) return List.of();
            return List.of(new Target<I>() {
                @Override public Rect2i getArea() { return screen.markArea(); }

                @Override public void accept(I value) {
                    // 拖动途中机器可能开工，放下时再检查一次并沿用手动标记的菜单请求
                    if (value instanceof ItemStack stack && screen.canMark(stack)) screen.mark(stack.copyWithCount(1));
                }
            });
        }

        @Override public void onComplete() {}
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("jei.miststar.machine." + key, args);
    }

    private static final class Category implements IRecipeCategory<RecipeHolder<MachineRecipe>> {
        private final Operation operation;
        private final IDrawable icon, arrow;

        Category(IGuiHelper gui, Operation operation) {
            this.operation = operation;
            icon = gui.createDrawableItemStack(Machines.item("iron_" + operation.kind).getDefaultInstance());
            arrow = gui.getRecipeArrow();
        }

        @Override public RecipeType<RecipeHolder<MachineRecipe>> getRecipeType() { return operation.type; }
        @Override public Component getTitle() { return text(operation.kind); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return operation.kind.equals("freezer") ? 63 : 51; }

        private static void input(IRecipeLayoutBuilder layout, int x, Ingredient ingredient, int count) {
            // 标签中的每个替代品都显示实际批量，避免修改 Ingredient 缓存的物品栈
            var choices = Arrays.stream(ingredient.getItems()).map(stack -> stack.copyWithCount(count)).toList();
            layout.addInputSlot(x, 5).setStandardSlotBackground().addItemStacks(choices);
        }

        @Override public void setRecipe(IRecipeLayoutBuilder layout, RecipeHolder<MachineRecipe> holder,
                                        IFocusGroup focuses) {
            var recipe = holder.value();
            int slots = recipe.getIngredients().size() + (recipe.water() > 0 ? 1 : 0);
            int x = 30 - (slots - 1) * 12;
            if (recipe.water() > 0) {
                layout.addInputSlot(x, 5).setStandardSlotBackground()
                        .setFluidRenderer(recipe.water(), false, 16, 16).addFluidStack(Fluids.WATER, recipe.water());
                x += 24;
            }
            if (recipe.firstCount() > 0) input(layout, x, recipe.first(), recipe.firstCount());
            if (recipe.secondCount() > 0) input(layout, x + 24, recipe.second(), recipe.secondCount());
            layout.addOutputSlot(134, 5).setOutputSlotBackground().addItemStack(recipe.output().copy())
                    .addRichTooltipCallback((slot, tooltip) -> tooltip.add(chance(recipe)));
        }

        private static Component chance(MachineRecipe recipe) {
            String percent = new BigDecimal(Float.toString(recipe.chance())).movePointRight(2)
                    .stripTrailingZeros().toPlainString();
            return text("chance", percent);
        }

        @Override public void draw(RecipeHolder<MachineRecipe> holder, IRecipeSlotsView slots,
                                   GuiGraphics graphics, double mouseX, double mouseY) {
            var recipe = holder.value();
            var font = Minecraft.getInstance().font;
            arrow.draw(graphics, 94 - arrow.getWidth() / 2, 13 - arrow.getHeight() / 2);
            graphics.drawString(font, chance(recipe), 2, 28, 0x205453, false);
            if (recipe.water() > 0) {
                var water = text("water", recipe.water());
                graphics.drawString(font, water, 166 - font.width(water), 28, 0x214e83, false);
            }
            var energy = text("energy", 16 * recipe.ticks());
            graphics.drawString(font, text("iron", recipe.ticks()), 2, 40, 0x303030, false);
            graphics.drawString(font, energy, 166 - font.width(energy), 40, 0x303030, false);
            if (recipe.kind().equals("freezer")) {
                var mode = Component.translatable("machine.miststar.mode." + recipe.mode());
                graphics.drawString(font, mode, 2, 52, 0x214e83, false);
            }
        }

        @Override public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<MachineRecipe> holder,
                                         IRecipeSlotsView slots, double mouseX, double mouseY) {
            if (mouseY < 38 || mouseY >= 50) return;
            tooltip.add(text("powered"));
            if (!operation.kind.equals("freezer")) tooltip.add(text("manual"));
        }
    }
}
