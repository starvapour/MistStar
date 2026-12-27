package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

record MachineRecipe(String kind, Ingredient first, int firstCount, Ingredient second, int secondCount,
                     ItemStack output, float chance, int water, int mode, int ticks) implements Recipe<RecipeInput> {
    private static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, "miststar");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, "miststar");
    static final DeferredHolder<RecipeType<?>, RecipeType<MachineRecipe>> TYPE =
            TYPES.register("machine", () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath("miststar", "machine")));
    static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER =
            SERIALIZERS.register("machine", Serializer::new);

    static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    // 1.21.1 重载和客户端同步均会替换配方表，同一管理器只在新表到达时复制列表
    private record Snapshot(Collection<RecipeHolder<?>> source, List<RecipeHolder<MachineRecipe>> recipes) {}
    private static final Map<RecipeManager, Snapshot> CACHE = new WeakHashMap<>();

    static synchronized List<RecipeHolder<MachineRecipe>> all(Level level) {
        if (level == null) return List.of();
        RecipeManager manager = level.getRecipeManager();
        var source = manager.getRecipes();
        var snapshot = CACHE.get(manager);
        if (snapshot == null || snapshot.source != source) {
            snapshot = new Snapshot(source, manager.getAllRecipesFor(TYPE.get()));
            CACHE.put(manager, snapshot);
        }
        return snapshot.recipes;
    }

    // 只有带水量和工序的输入才能匹配水制品，普通物品容器不能凭空制冰
    interface Input extends RecipeInput {
        String kind();
        int water();
        int mode();
    }

    @Override public boolean matches(RecipeInput input, Level level) {
        if (input instanceof Input machine) {
            if (!kind.equals(machine.kind()) || machine.water() < water || (water > 0 && mode != machine.mode())) return false;
        } else if (water > 0) return false;
        ItemStack a = ItemStack.EMPTY, b = ItemStack.EMPTY;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (a.isEmpty()) a = stack;
            else if (b.isEmpty()) b = stack;
            else return false;
        }
        return accepts(a, b) || (secondCount > 0 && accepts(b, a));
    }

    private boolean accepts(ItemStack a, ItemStack b) {
        return a.getCount() >= firstCount && b.getCount() >= secondCount && first.test(a) && second.test(b);
    }

    @Override public boolean canCraftInDimensions(int width, int height) {
        return width * height >= (secondCount > 0 ? 2 : firstCount > 0 ? 1 : 0);
    }

    @Override public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> slots = NonNullList.create();
        if (firstCount > 0) slots.add(first);
        if (secondCount > 0) slots.add(second);
        return slots;
    }

    @Override public boolean isIncomplete() {
        return (firstCount > 0 && first.hasNoItems()) || (secondCount > 0 && second.hasNoItems());
    }

    // 概率只在机器提交一批时结算，配方查询和装配预览不掷骰
    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return output.copy(); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return output; }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }

    private DataResult<MachineRecipe> validate() {
        if (first.isEmpty() != (firstCount == 0) || second.isEmpty() != (secondCount == 0))
            return DataResult.error(() -> "Ingredient and count must be supplied together");
        if (firstCount == 0 && (secondCount != 0 || water == 0))
            return DataResult.error(() -> "Expected a first ingredient or a water recipe");
        if ((water > 0) != (mode < 4) || (water > 0 && !kind.equals("freezer")))
            return DataResult.error(() -> "Water requires freezer mode 0 through 3, solid inputs use mode 4");
        if (!(chance > 0 && chance <= 1))
            return DataResult.error(() -> "Chance must be positive and at most one");
        return switch (kind) {
            case "mill", "press", "sifter" -> secondCount == 0 ? DataResult.success(this)
                    : DataResult.error(() -> kind + " has a single input");
            case "alloy", "freezer" -> DataResult.success(this);
            default -> DataResult.error(() -> "Unsupported machine " + kind);
        };
    }

    static final class Serializer implements RecipeSerializer<MachineRecipe> {
        private static final MapCodec<MachineRecipe> CODEC = RecordCodecBuilder.<MachineRecipe>mapCodec(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(MachineRecipe::kind),
                Ingredient.CODEC_NONEMPTY.optionalFieldOf("first", Ingredient.EMPTY).forGetter(MachineRecipe::first),
                Codec.intRange(0, 64).optionalFieldOf("first_count", 0).forGetter(MachineRecipe::firstCount),
                Ingredient.CODEC_NONEMPTY.optionalFieldOf("second", Ingredient.EMPTY).forGetter(MachineRecipe::second),
                Codec.intRange(0, 64).optionalFieldOf("second_count", 0).forGetter(MachineRecipe::secondCount),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MachineRecipe::output),
                Codec.FLOAT.optionalFieldOf("chance", 1f).forGetter(MachineRecipe::chance),
                Codec.intRange(0, 1_000_000).optionalFieldOf("water", 0).forGetter(MachineRecipe::water),
                Codec.intRange(0, 4).optionalFieldOf("mode", 4).forGetter(MachineRecipe::mode),
                Codec.intRange(1, 1_000_000).fieldOf("ticks").forGetter(MachineRecipe::ticks)
        ).apply(i, MachineRecipe::new)).validate(MachineRecipe::validate);

        private static final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> STREAM =
                StreamCodec.ofMember(MachineRecipe::write, MachineRecipe::read);

        @Override public MapCodec<MachineRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() { return STREAM; }
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(kind, 16);
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, first);
        buf.writeVarInt(firstCount);
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, second);
        buf.writeVarInt(secondCount);
        ItemStack.STREAM_CODEC.encode(buf, output);
        buf.writeFloat(chance);
        buf.writeVarInt(water);
        buf.writeVarInt(mode);
        buf.writeVarInt(ticks);
    }

    private static MachineRecipe read(RegistryFriendlyByteBuf buf) {
        return new MachineRecipe(buf.readUtf(16),
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf), buf.readVarInt(),
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf), buf.readVarInt(),
                ItemStack.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }
}
