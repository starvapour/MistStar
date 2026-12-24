package cn.miststar;

import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class PlanetEcology {
    static final ResourceLocation NUCLEAR_WASTELAND=ResourceLocation.parse("miststar:nuclear_wasteland");

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void hangingTip(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                || !nativeWorld(player.level())) return;
        var state=event.getPlacedBlock();
        if (state.is(Blocks.POINTED_DRIPSTONE)
                && state.getValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION)==net.minecraft.core.Direction.DOWN
                && event.getLevel().getBlockState(event.getPos().above()).is(Blocks.DRIPSTONE_BLOCK))
            Wildlife.award(player,"hanging_tip");
    }

    public static boolean closedGates(Level level) {
        return nativeWorld(level) || Transit.lunar(level) || level.dimension()==Cocoon.KEY;
    }

    public static boolean nativeWorld(Level level) {
        return level.dimension()==Transit.STAR || Transit.home(level);
    }

    // 常规环境刷怪在初始化之前拦截，手工放生及其他路径另在入场时检查。
    @SubscribeEvent
    public static void spawning(FinalizeSpawnEvent event) {
        if (!nativeWorld(event.getLevel().getLevel())) return;
        switch (event.getSpawnType()) {
            case NATURAL, CHUNK_GENERATION, PATROL, EVENT -> {
                if (BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).getNamespace().equals("minecraft"))
                    event.setSpawnCancelled(true);
            }
            default -> {}
        }
    }

    private static boolean foreignMob(net.minecraft.world.entity.Entity mob) {
        // 岚星动物也继承原版基类，必须核对注册来源。
        return (mob instanceof Animal || mob instanceof WaterAnimal || mob instanceof AmbientCreature
                || mob instanceof AbstractVillager || mob instanceof Spider)
                && BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals("minecraft");
    }

    @SubscribeEvent
    public static void travel(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event) {
        var mob=event.getEntity();
        if (!(mob.level() instanceof net.minecraft.server.level.ServerLevel world) || !foreignMob(mob)) return;
        var target=world.getServer().getLevel(event.getDimension());
        if (target!=null && nativeWorld(target)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void joining(EntityJoinLevelEvent event) {
        var mob=event.getEntity();
        if (event.loadedFromDisk() || event.getLevel().isClientSide || !nativeWorld(event.getLevel())) return;
        if (foreignMob(mob)) event.setCanceled(true);
    }

    static boolean foreignPlant(Block block) {
        var id=BuiltInRegistries.BLOCK.getKey(block);
        if (!id.getNamespace().equals("minecraft")) return false;
        var state=block.defaultBlockState();
        return block instanceof BushBlock || state.is(BlockTags.LEAVES) || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.FLOWERS) || state.is(BlockTags.CORALS) || state.is(BlockTags.CORAL_BLOCKS)
                || id.getPath().endsWith("_coral_fan") || id.getPath().startsWith("potted_")
                || switch (id.getPath()) {
                    case "sugar_cane","cactus","bamboo","kelp","kelp_plant","sea_pickle","vine","cocoa",
                         "melon","pumpkin","carved_pumpkin","jack_o_lantern","brown_mushroom_block","red_mushroom_block","mushroom_stem",
                         "moss_block","moss_carpet","glow_lichen","spore_blossom","hanging_roots","rooted_dirt",
                         "big_dripleaf","big_dripleaf_stem","cave_vines","cave_vines_plant","lily_pad","bee_nest","turtle_egg",
                         "frogspawn","sniffer_egg","chorus_flower","chorus_plant","weeping_vines","twisting_vines" -> true;
                    default -> false;
                };
    }

    // 只筛选岚星调查终端的候选图标，保持配方本身和普通世界的标签兼容。
    static ItemStack[] guideChoices(Level world,ItemStack[] choices) {
        if (!nativeWorld(world)) return choices;
        return java.util.Arrays.stream(choices).filter(stack->!foreignItem(stack.getItem())).toArray(ItemStack[]::new);
    }

    static boolean foreignItem(Item item) {
        if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) return false;
        return item instanceof MobBucketItem || item instanceof SpawnEggItem || item==Items.EGG
                || item==Items.DRIED_KELP || item==Items.DRIED_KELP_BLOCK
                || item==Items.APPLE || item==Items.GOLDEN_APPLE || item==Items.ENCHANTED_GOLDEN_APPLE
                || item==Items.GOLDEN_CARROT || item==Items.GLISTERING_MELON_SLICE || item==Items.MELON_SLICE
                || item==Items.BEETROOT || item==Items.WHEAT || item==Items.BAKED_POTATO || item==Items.POISONOUS_POTATO
                || item instanceof BlockItem block && foreignPlant(block.getBlock());
    }

    private static void deny(PlayerInteractEvent.RightClickItem event) {
        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void use(PlayerInteractEvent.RightClickItem event) {
        if (nativeWorld(event.getLevel()) && foreignItem(event.getItemStack().getItem())) deny(event);
    }

    @SubscribeEvent
    public static void placing(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && nativeWorld(level)
                && foreignPlant(event.getPlacedBlock().getBlock())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var level=event.getLevel();
        if (!nativeWorld(level)) return;
        if (foreignItem(event.getItemStack().getItem())) {
            event.setUseItem(TriState.FALSE);
            return;
        }
        if (!event.getItemStack().is(Items.BONE_MEAL)) return;
        var pos=event.getPos();
        var state=level.getBlockState(pos);
        if (foreignPlant(state.getBlock())) {
            event.setUseItem(TriState.FALSE);
            return;
        }
        if (state.getBlock() instanceof BonemealableBlock plant && plant.isValidBonemealTarget(level,pos,state)) return;
        if (level.getBlockState(pos.relative(event.getFace())).is(Blocks.WATER)) event.setUseItem(TriState.FALSE);
    }

    static void dispensers() {
        // 只包装已有特殊行为。岚星鱼桶复用原版行为，因此运行时还需检查实际物品。
        for (var item:BuiltInRegistries.ITEM) {
            if (!(item==Items.CARVED_PUMPKIN || item==Items.JACK_O_LANTERN || item instanceof SpawnEggItem || item instanceof MobBucketItem || item==Items.EGG
                || item==Items.DRIED_KELP || item==Items.DRIED_KELP_BLOCK
                || item==Items.APPLE || item==Items.GOLDEN_APPLE || item==Items.ENCHANTED_GOLDEN_APPLE
                || item==Items.GOLDEN_CARROT || item==Items.GLISTERING_MELON_SLICE || item==Items.MELON_SLICE
                || item==Items.BEETROOT || item==Items.WHEAT || item==Items.BAKED_POTATO || item==Items.POISONOUS_POTATO)
                    || !foreignItem(item)) continue;
            var behavior=DispenserBlock.DISPENSER_REGISTRY.get(item);
            DispenserBlock.registerBehavior(item,(source,stack) ->
                    nativeWorld(source.level()) && foreignItem(stack.getItem()) ? stack : behavior.dispense(source,stack));
        }
        var original=DispenserBlock.DISPENSER_REGISTRY.get(Items.BONE_MEAL);
        DispenserBlock.registerBehavior(Items.BONE_MEAL,(source,stack) -> {
            var pos=source.pos().relative(source.state().getValue(DispenserBlock.FACING));
            var target=source.level().getBlockState(pos);
            if (nativeWorld(source.level()) && (target.is(Blocks.WATER) || foreignPlant(target.getBlock()))) return stack;
            return original.dispense(source,stack);
        });
    }
}
