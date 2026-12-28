package cn.miststar;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MachineUpgradeRecipe extends ShapedRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=
            DeferredRegister.create(Registries.RECIPE_SERIALIZER,"miststar");
    private static final DeferredHolder<RecipeSerializer<?>,Serializer> SERIALIZER=
            SERIALIZERS.register("machine_upgrade",Serializer::new);

    static void register(IEventBus bus) { SERIALIZERS.register(bus); }

    private final ShapedRecipe base;
    private final Item previous;

    private MachineUpgradeRecipe(ShapedRecipe base,Item previous) {
        super(base.getGroup(),base.category(),base.pattern,base.getResultItem(RegistryAccess.EMPTY),base.showNotification());
        this.base=base;
        this.previous=previous;
    }

    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }

    @Override public boolean matches(CraftingInput grid,Level level) {
        return !assemble(grid,level.registryAccess()).isEmpty();
    }

    @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider access) {
        // 原版负责裁边后的正反图案匹配。每次都从当前实物转移，不能在共享配方或预览中缓存库存
        if (!pattern.matches(grid)) return ItemStack.EMPTY;
        ItemStack source=ItemStack.EMPTY;
        for (var stack:grid.items()) if (stack.is(previous)) {
            if (!source.isEmpty() || stack.getCount()>stack.getMaxStackSize()) return ItemStack.EMPTY;
            source=stack;
        }
        var result=super.assemble(grid,access);
        if (source.isEmpty() || result.getCount()!=1 || !MachineWrench.isNext(previous,result.getItem())) return ItemStack.EMPTY;
        return MachineWrench.upgrade(source.copyWithCount(1),result,access) && result.getCount()==1?result:ItemStack.EMPTY;
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput grid) {
        // 前代机身随升级消耗，不能再以容器形式返还第二份库存
        var remaining=super.getRemainingItems(grid);
        for (int i=0;i<grid.size();i++) if (grid.getItem(i).is(previous)) remaining.set(i,ItemStack.EMPTY);
        return remaining;
    }

    private static DataResult<Item> previous(ShapedRecipePattern.Data data) {
        var source=data.key().get('U');
        if (source==null || source.isCustom() || source.getValues().length!=1
                || !(source.getValues()[0] instanceof Ingredient.ItemValue value)
                || data.pattern().stream().flatMapToInt(String::chars).filter(c->c=='U').count()!=1
                || data.key().values().stream().filter(source::equals).count()!=1)
            return DataResult.error(()->"An upgrade needs one U slot with an exact item ID");
        return DataResult.success(value.item().getItem());
    }

    private static DataResult<MachineUpgradeRecipe> upgrade(ShapedRecipe base,Item previous) {
        var output=base.getResultItem(RegistryAccess.EMPTY);
        if (output.getCount()!=1 || !MachineWrench.isNext(previous,output.getItem()))
            return DataResult.error(()->"An upgrade must produce one item of the next tier in the same family");
        return DataResult.success(new MachineUpgradeRecipe(base,previous));
    }

    private static final class Serializer implements RecipeSerializer<MachineUpgradeRecipe> {
        private static final MapCodec<MachineUpgradeRecipe> CODEC=new MapCodec<>() {
            @Override public <T> Stream<T> keys(DynamicOps<T> ops) {
                return ShapedRecipe.Serializer.CODEC.keys(ops);
            }
            @Override public <T> DataResult<MachineUpgradeRecipe> decode(DynamicOps<T> ops,MapLike<T> input) {
                return ShapedRecipePattern.Data.MAP_CODEC.decode(ops,input).flatMap(MachineUpgradeRecipe::previous)
                        .flatMap(item->ShapedRecipe.Serializer.CODEC.decode(ops,input).flatMap(base->upgrade(base,item)));
            }
            @Override public <T> RecordBuilder<T> encode(MachineUpgradeRecipe recipe,DynamicOps<T> ops,RecordBuilder<T> prefix) {
                return ShapedRecipe.Serializer.CODEC.encode(recipe.base,ops,prefix);
            }
        };
        // 原版网络图案不含字符键，另外同步前代物品以识别镜像和偏移后的 U 格
        private static final StreamCodec<RegistryFriendlyByteBuf,MachineUpgradeRecipe> STREAM=StreamCodec.composite(
                ShapedRecipe.Serializer.STREAM_CODEC,r->r.base,
                ByteBufCodecs.registry(Registries.ITEM),r->r.previous,MachineUpgradeRecipe::new);

        @Override public MapCodec<MachineUpgradeRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf,MachineUpgradeRecipe> streamCodec() { return STREAM; }
    }
}
