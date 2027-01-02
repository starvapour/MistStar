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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.fluids.FluidStack;

record IndustrialRecipe(String kind,int tier,String line,Ingredient first,int firstCount,Ingredient second,int secondCount,
                        ItemStack output,ItemStack byproduct,FluidStack inputFluid,FluidStack outputFluid,
                        boolean mold,int mode,int ticks,ItemStack bark,FluidStack secondaryFluid) implements Recipe<RecipeInput> {
    IndustrialRecipe(String kind,int tier,String line,Ingredient first,int firstCount,Ingredient second,int secondCount,
                     ItemStack output,ItemStack byproduct,FluidStack inputFluid,FluidStack outputFluid,
                     boolean mold,int mode,int ticks,ItemStack bark) {
        this(kind,tier,line,first,firstCount,second,secondCount,output,byproduct,inputFluid,outputFluid,mold,mode,ticks,bark,FluidStack.EMPTY);
    }

    IndustrialRecipe(String kind,int tier,String line,Ingredient first,int firstCount,Ingredient second,int secondCount,
                     ItemStack output,ItemStack byproduct,FluidStack inputFluid,FluidStack outputFluid,boolean mold,int mode,int ticks) {
        this(kind,tier,line,first,firstCount,second,secondCount,output,byproduct,inputFluid,outputFluid,mold,mode,ticks,ItemStack.EMPTY);
    }

    private static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, "miststar");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, "miststar");
    static final DeferredHolder<RecipeType<?>, RecipeType<IndustrialRecipe>> TYPE =
            TYPES.register("industry", () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath("miststar", "industry")));
    static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER =
            SERIALIZERS.register("industry", Serializer::new);

    static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    // 1.21.1 重载和客户端同步均会替换配方表，同一管理器只在新表到达时复制列表
    private record Snapshot(Collection<RecipeHolder<?>> source, List<RecipeHolder<IndustrialRecipe>> recipes) {}
    private static final Map<RecipeManager, Snapshot> CACHE = new WeakHashMap<>();

    static synchronized List<RecipeHolder<IndustrialRecipe>> all(Level level) {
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

    interface Input extends RecipeInput {
        String kind();
        int tier();
        String line();
        int mode();
        FluidStack fluid();
        default FluidStack lava() { return FluidStack.EMPTY; }
    }

    // 造石机的第二进料仓常驻一桶熔岩，仅黑曜石在完工时消耗。
    static final int LAVA_MB=1000;

    FluidStack lavaInput() {
        return kind.equals("rock_former") ? new FluidStack(Fluids.LAVA,LAVA_MB) : FluidStack.EMPTY;
    }

    boolean hasLava(FluidStack lava) {
        return !kind.equals("rock_former") || lava.is(Fluids.LAVA) && lava.getAmount()>=LAVA_MB;
    }

    boolean complete(ItemStack a,ItemStack b,FluidStack fluid) {
        return complete(a,b,fluid,FluidStack.EMPTY);
    }

    boolean complete(ItemStack a,ItemStack b,FluidStack fluid,FluidStack lava) {
        return hasLava(lava) && first.test(a) && a.getCount()>=firstCount && second.test(b) && b.getCount()>=secondCount
                && (inputFluid.isEmpty() || FluidStack.isSameFluidSameComponents(inputFluid,fluid)
                && fluid.getAmount()>=inputFluid.getAmount());
    }

    boolean acceptsTier(int machineTier) {
        // 同种晶矿在能脉档改用四倍分选配方
        if (machineTier<tier) return false;
        return !line.equals("sorting") || machineTier<5 || (machineTier==5 && tier==5);
    }

    @Override public boolean matches(RecipeInput in,Level level) {
        return in instanceof Input machine && machine.kind().equals(kind) && acceptsTier(machine.tier())
                && (line.isEmpty() || line.equals(machine.line())) && (mode<0 || mode==machine.mode())
                && complete(in.size()>0?in.getItem(0):ItemStack.EMPTY,in.size()>1?in.getItem(1):ItemStack.EMPTY,machine.fluid(),machine.lava());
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

    @Override public boolean isSpecial() { return true; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) { return output.copy(); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return output; }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TYPE.get(); }

    private DataResult<IndustrialRecipe> validate() {
        if ((firstCount==0)!=first.isEmpty() || (secondCount==0)!=second.isEmpty() || secondCount>0 && firstCount==0)
            return DataResult.error(()->"Missing ingredient or incorrect count");
        if (firstCount==0 && inputFluid.isEmpty() || mold && (firstCount==0 || secondCount==0 && inputFluid.isEmpty()))
            return DataResult.error(()->"An operation must consume an input");
        if (kind.equals("rock_former") && (mode<0 || mode>2 || firstCount!=0 || !inputFluid.is(Fluids.WATER)
                || !byproduct.isEmpty() || !outputFluid.isEmpty()))
            return DataResult.error(()->"Rock forming requires water and a lava reservoir");
        if (!bark.isEmpty() && !kind.equals("sawmill")) return DataResult.error(()->"Bark needs a sawmill");
        if (!byproduct.isEmpty() && !MachineEntity.hasSecondary(kind))
            return DataResult.error(()->"No secondary output for "+kind);
        if (!inputFluid.isEmpty() && !IndustrialFluids.inlet(kind,tier) || !outputFluid.isEmpty() && !IndustrialFluids.outlet(kind))
            return DataResult.error(()->"Missing fluid port on "+kind);
        if (!secondaryFluid.isEmpty() && (outputFluid.isEmpty() || !IndustrialFluids.paired(line)))
            return DataResult.error(()->"Missing paired fluid outlets on "+line);
        if (kind.equals("freezer") && (!inputFluid.isEmpty() || !outputFluid.isEmpty()) && (!line.equals("cryo") || mode!=4))
            return DataResult.error(()->"Cryogenic assembly requires solid mode");
        if (output.isEmpty() && outputFluid.isEmpty())
            return DataResult.error(()->"Missing primary product");
        if (inputFluid.getAmount()>MachineEntity.WATER || outputFluid.getAmount()>MachineEntity.WATER
                || secondaryFluid.getAmount()>MachineEntity.WATER)
            return DataResult.error(()->"Fluid exceeds machine capacity");
        if (!MachineGuide.TYPES.contains(kind) || !line.isEmpty() && Factories.PLANS.stream().noneMatch(
                plan->plan.id().equals(line) && plan.kind().equals(kind) && plan.tier()<=tier))
            return DataResult.error(()->"Invalid processing line "+line+" for "+kind);
        return DataResult.success(this);
    }

    static final class Serializer implements RecipeSerializer<IndustrialRecipe> {
        private static final MapCodec<IndustrialRecipe> CODEC=RecordCodecBuilder.<IndustrialRecipe>mapCodec(i->i.group(
                Codec.STRING.fieldOf("kind").forGetter(IndustrialRecipe::kind),
                Codec.intRange(0,5).optionalFieldOf("tier",0).forGetter(IndustrialRecipe::tier),
                Codec.STRING.optionalFieldOf("line","").forGetter(IndustrialRecipe::line),
                Ingredient.CODEC_NONEMPTY.optionalFieldOf("first",Ingredient.EMPTY).forGetter(IndustrialRecipe::first),
                Codec.intRange(0,64).optionalFieldOf("first_count",0).forGetter(IndustrialRecipe::firstCount),
                Ingredient.CODEC_NONEMPTY.optionalFieldOf("second",Ingredient.EMPTY).forGetter(IndustrialRecipe::second),
                Codec.intRange(0,64).optionalFieldOf("second_count",0).forGetter(IndustrialRecipe::secondCount),
                ItemStack.STRICT_CODEC.optionalFieldOf("result",ItemStack.EMPTY).forGetter(IndustrialRecipe::output),
                ItemStack.STRICT_CODEC.optionalFieldOf("byproduct",ItemStack.EMPTY).forGetter(IndustrialRecipe::byproduct),
                FluidStack.CODEC.optionalFieldOf("input_fluid",FluidStack.EMPTY).forGetter(IndustrialRecipe::inputFluid),
                FluidStack.CODEC.optionalFieldOf("output_fluid",FluidStack.EMPTY).forGetter(IndustrialRecipe::outputFluid),
                Codec.BOOL.optionalFieldOf("mold",false).forGetter(IndustrialRecipe::mold),
                Codec.intRange(-1,4).optionalFieldOf("mode",-1).forGetter(IndustrialRecipe::mode),
                Codec.intRange(1,32000).fieldOf("ticks").forGetter(IndustrialRecipe::ticks),
                ItemStack.STRICT_CODEC.optionalFieldOf("bark",ItemStack.EMPTY).forGetter(IndustrialRecipe::bark),
                FluidStack.CODEC.optionalFieldOf("secondary_fluid",FluidStack.EMPTY).forGetter(IndustrialRecipe::secondaryFluid)
        ).apply(i,IndustrialRecipe::new)).validate(IndustrialRecipe::validate);

        @Override public MapCodec<IndustrialRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf,IndustrialRecipe> streamCodec() {
            return StreamCodec.ofMember(IndustrialRecipe::write,IndustrialRecipe::read);
        }
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(kind);
        buf.writeVarInt(tier);
        buf.writeUtf(line);
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf,first);
        buf.writeVarInt(firstCount);
        Ingredient.CONTENTS_STREAM_CODEC.encode(buf,second);
        buf.writeVarInt(secondCount);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,output);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,byproduct);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buf,inputFluid);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buf,outputFluid);
        buf.writeBoolean(mold);
        buf.writeVarInt(mode);
        buf.writeVarInt(ticks);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,bark);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buf,secondaryFluid);
    }

    private static IndustrialRecipe read(RegistryFriendlyByteBuf buf) {
        return new IndustrialRecipe(buf.readUtf(),buf.readVarInt(),buf.readUtf(),
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf),buf.readVarInt(),
                Ingredient.CONTENTS_STREAM_CODEC.decode(buf),buf.readVarInt(),
                ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                FluidStack.OPTIONAL_STREAM_CODEC.decode(buf),FluidStack.OPTIONAL_STREAM_CODEC.decode(buf),
                buf.readBoolean(),buf.readVarInt(),buf.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                FluidStack.OPTIONAL_STREAM_CODEC.decode(buf));
    }
}
