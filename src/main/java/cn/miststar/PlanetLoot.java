package cn.miststar;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class PlanetLoot extends LootModifier {
    static final String WRECK="stripe_tree_cracked_boat_relic";
    private static final net.minecraft.resources.ResourceLocation SHELF=net.minecraft.resources.ResourceLocation.parse("miststar:rainbow_shelf");
    private static final MapCodec<PlanetLoot> CODEC=RecordCodecBuilder.mapCodec(i -> codecStart(i).apply(i,PlanetLoot::new));

    static void register(IEventBus bus) {
        var types=DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,"miststar");
        types.register("local_ecology",() -> CODEC);
        types.register(bus);
    }

    private PlanetLoot(LootItemCondition[] conditions) { super(conditions); }

    @Override public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> drops,LootContext context) {
        if (context.hasParam(LootContextParams.BLOCK_STATE)) FigurineDrops.harvest(drops,context);
        if (!PlanetEcology.nativeWorld(context.getLevel())) return drops;
        var state=context.getParamOrNull(LootContextParams.BLOCK_STATE);
        var id=context.getQueriedLootTableId();
        boolean fishing=id.getNamespace().equals("minecraft") && id.getPath().startsWith("gameplay/fishing");
        boolean bonus=id.getNamespace().equals("minecraft") && id.getPath().equals("chests/spawn_bonus_chest");
        if (!fishing && !bonus && (state==null || !state.is(Miststar.POD.get()))) return drops;
        // 先按原表抽取，保留精准采集、爆炸衰减和钓鱼运气的结果
        drops.replaceAll(stack -> {
            if (fishing && stack.is(Items.STICK)) {
                var origin=context.getParamOrNull(LootContextParams.ORIGIN);
                if (origin!=null && context.getLevel().getBiome(net.minecraft.core.BlockPos.containing(origin)).is(SHELF))
                    return new ItemStack(Wildlife.get(WRECK));
            }
            if (fishing && stack.is(Items.NAUTILUS_SHELL))
                return new ItemStack(Wildlife.get("gilded_crown_turtle_shell"),stack.getCount());
            if (stack.is(ItemTags.FISHES)) {
                if (fishing && context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof net.minecraft.world.entity.projectile.FishingHook hook)
                    return SeaFishing.catchItem(hook,stack.getCount());
                return new ItemStack(Wildlife.get("leaper"),stack.getCount());
            }
            // 保留杂物抽取次数，水面漂来的断杆和线头不能用来引种森林或沙床植物。
            if (fishing && stack.is(Items.BAMBOO)) return new ItemStack(Items.STICK,stack.getCount());
            if (fishing && stack.is(Items.LILY_PAD)) return new ItemStack(Items.STRING,stack.getCount());
            if (bonus && stack.is(ItemTags.LOGS)) return new ItemStack(Miststar.STRIPE_LOG.get(),stack.getCount());
            if (bonus && stack.is(ItemTags.PLANKS)) return new ItemStack(Miststar.STRIPE_PLANKS.get(),stack.getCount());
            if (bonus && stack.is(Items.APPLE))
                return new ItemStack(Wildlife.get("bubble_cap"),stack.getCount());
            return stack;
        });
        return drops;
    }
}
