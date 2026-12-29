package cn.miststar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 由 JEI 在客户端发现。掉落使用静态索引，工坊使用当前世界同步的配方。 */
@JeiPlugin
public final class MiststarJei implements IModPlugin {
    private static final String KEY = "jei.miststar.drop.";
    private static final ResourceLocation INDEX = id("jei/drops.json");
    static final RecipeType<Drop> ENTITIES = new RecipeType<>(id("entity_drops"), Drop.class);
    static final RecipeType<Drop> BLOCKS = new RecipeType<>(id("block_drops"), Drop.class);

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("miststar", path);
    }

    @Override public ResourceLocation getPluginUid() { return id("drops"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new Category(gui, ENTITIES, "entities", new ItemStack(Wildlife.egg("furball"))),
                new Category(gui, BLOCKS, "blocks", new ItemStack(Miststar.STRIPE_LOG.get())));
        MachineJei.categories(registration, gui);
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        MachineJei.catalysts(registration);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        MachineJei.handlers(registration);
        PdaJei.register(registration);
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        MachineJei.recipes(registration);
        List<Drop> entities = new ArrayList<>(), blocks = new ArrayList<>();
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(INDEX)) {
            var rows = JsonParser.parseReader(reader).getAsJsonArray();
            for (int i = 0; i < rows.size(); i++) {
                try {
                    JsonObject row = rows.get(i).getAsJsonObject();
                    boolean block = GsonHelper.getAsBoolean(row, "block");
                    (block ? blocks : entities).add(read(row, block));
                } catch (RuntimeException ex) {
                    LogUtils.getLogger().warn("Skipping invalid drop in {} at index {}", INDEX, i, ex);
                }
            }
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().error("Could not read {}", INDEX, ex);
            return;
        }
        registration.addRecipes(ENTITIES, entities);
        registration.addRecipes(BLOCKS, blocks);
    }

    record Drop(ResourceLocation source, Component name, ItemStack input, ItemStack output,
                String method, int min, int max, List<Component> conditions) {
        Component action() { return Component.translatable(KEY + "method." + method); }

        Component amount() {
            Object amount = max < 0 ? Component.translatable(KEY + "at_least", min)
                    : min == max ? min : Component.translatable(KEY + "range", min, max);
            return Component.translatable(KEY + "amount", amount);
        }

        void details(ITooltipBuilder tooltip) {
            tooltip.add(name);
            tooltip.add(action().copy().append("  ").append(amount()));
            tooltip.addAll(conditions);
        }
    }

    private static Drop read(JsonObject row, boolean block) {
        var source = ResourceLocation.parse(GsonHelper.getAsString(row, "source"));
        Component name;
        Item input;
        if (block) {
            var type = BuiltInRegistries.BLOCK.getOptional(source).orElseThrow();
            name = type.getName();
            input = type.asItem();
            if (input == Items.AIR) input = BuiltInRegistries.ITEM.getOptional(source).orElse(Items.AIR);
        } else {
            name = BuiltInRegistries.ENTITY_TYPE.getOptional(source).orElseThrow().getDescription();
            input = BuiltInRegistries.ITEM.getOptional(source.withSuffix("_spawn_egg")).orElse(Items.AIR);
        }
        if (row.has("input")) input = item(row, "input");
        ItemStack icon = input.getDefaultInstance();
        if (block && !icon.isEmpty() && !I18n.exists(source.toLanguageKey("block"))) name = icon.getHoverName();
        int min = GsonHelper.getAsInt(row, "min"), max = GsonHelper.getAsInt(row, "max");
        if (min < 0 || max != -1 && (max < min || max == 0)) throw new IllegalArgumentException("Invalid count");
        ItemStack output = item(row, "result").getDefaultInstance();
        if (min == max && max <= output.getMaxStackSize()) output.setCount(max);
        List<Component> conditions = new ArrayList<>();
        for (JsonElement entry : GsonHelper.getAsJsonArray(row, "conditions")) {
            JsonArray parts = entry.getAsJsonArray();
            Object[] args = new Object[parts.size() - 1];
            for (int i = 0; i < args.length; i++) {
                String arg = parts.get(i + 1).getAsString();
                args[i] = arg.startsWith("item.") || arg.startsWith("block.") || arg.startsWith("entity.")
                        ? Component.translatable(arg) : arg;
            }
            conditions.add(Component.translatable(KEY + parts.get(0).getAsString(), args));
        }
        return new Drop(source, name, icon, output, GsonHelper.getAsString(row, "method"), min, max, List.copyOf(conditions));
    }

    private static Item item(JsonObject row, String field) {
        var id = ResourceLocation.parse(GsonHelper.getAsString(row, field));
        return BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR)
                .orElseThrow(() -> new IllegalArgumentException(id.toString()));
    }

    private static final class Category implements IRecipeCategory<Drop> {
        private final RecipeType<Drop> type;
        private final Component title;
        private final IDrawable icon, arrow;

        Category(IGuiHelper gui, RecipeType<Drop> type, String key, ItemStack icon) {
            this.type = type;
            title = Component.translatable(KEY + key);
            this.icon = gui.createDrawableItemStack(icon);
            arrow = gui.getRecipeArrow();
        }

        @Override public RecipeType<Drop> getRecipeType() { return type; }
        @Override public Component getTitle() { return title; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 55; }

        @Override public void setRecipe(IRecipeLayoutBuilder layout, Drop drop, IFocusGroup focuses) {
            if (!drop.input.isEmpty()) layout.addInputSlot(2, 3).setStandardSlotBackground().addItemStack(drop.input);
            layout.addOutputSlot(148, 3).setOutputSlotBackground().addItemStack(drop.output)
                    .addRichTooltipCallback((slot, tooltip) -> drop.details(tooltip));
        }

        @Override public void draw(Drop drop, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
            var font = Minecraft.getInstance().font;
            int start = drop.input.isEmpty() ? 2 : 23;
            int arrowX = 143 - arrow.getWidth();
            arrow.draw(graphics, arrowX, 11 - arrow.getHeight() / 2);
            String name = drop.name.getString();
            if (font.width(name) > arrowX - start - 2)
                name = font.plainSubstrByWidth(name, arrowX - start - 2 - font.width("...")) + "...";
            graphics.drawString(font, name, start, 7, 0x303030, false);
            graphics.drawString(font, drop.action(), 2, 24, 0x205453, false);
            Component amount = drop.amount();
            graphics.drawString(font, amount, 166 - font.width(amount), 24, 0x303030, false);
            if (drop.conditions.isEmpty()) return;
            var note = Component.empty();
            for (var condition : drop.conditions) {
                if (!note.getSiblings().isEmpty()) note.append(" · ");
                note.append(condition);
            }
            var lines = font.split(note, 164 - font.width("..."));
            for (int i = 0; i < Math.min(lines.size(), 2); i++) {
                graphics.drawString(font, lines.get(i), 2, 35 + 10 * i, 0x444444, false);
            }
            if (lines.size() > 2) graphics.drawString(font, "...", 166 - font.width("..."), 45, 0x444444, false);
        }

        @Override public void getTooltip(ITooltipBuilder tooltip, Drop drop, IRecipeSlotsView slots, double x, double y) {
            if (x>=22 && x<143-arrow.getWidth() && y>=2 && y<19 || x>=150 && y>=35) drop.details(tooltip);
        }
    }
}
