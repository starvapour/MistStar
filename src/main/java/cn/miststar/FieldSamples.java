package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class FieldSamples extends Item {
    static final String SIEVE="sifting_frame", GAUGE="shoal_gauge";
    private static final Set<Item> MATERIALS=Set.of(Items.COBBLESTONE,Items.COBBLED_DEEPSLATE,Items.SAND,
            Items.GRAVEL,Items.DIRT,Items.TUFF);
    private static final DeferredRegister.DataComponents DATA=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"miststar");
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<ResourceLocation>> SAMPLE=DATA.registerComponentType(
            "sieve_sample",b->b.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> SHADE=DATA.registerComponentType(
            "gauge_shade",b->b.persistent(Codec.intRange(0,8)).networkSynchronized(ByteBufCodecs.VAR_INT));
    private static final Map<ServerPlayer,Trial> TRIALS=new WeakHashMap<>();
    private static final Map<ServerPlayer,Dip> DIPS=new WeakHashMap<>();
    private static final Map<ItemStack,Reading> PREVIOUS=new WeakHashMap<>();
    private final boolean sieve;

    private static final class Trial {
        final ItemStack frame;
        int until;
        boolean skipped;

        Trial(ItemStack frame) { this.frame=frame; }
    }

    private static final class Dip {
        final ItemStack gauge;
        final BlockPos target;
        int ticks;

        Dip(ItemStack gauge,BlockPos target) {
            this.gauge=gauge;
            this.target=target;
        }
    }

    private record Reading(UUID holder,boolean islands,int shade) {}

    static void register(IEventBus bus) {
        DATA.register(bus);
        Wildlife.item(SIEVE,()->new FieldSamples(true));
        Wildlife.item(GAUGE,()->new FieldSamples(false));
        var events=NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST,FieldSamples::skip);
        events.addListener(FieldSamples::pickedUp);
        events.addListener((PlayerTickEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer p) trial(p);
        });
        events.addListener((LivingDamageEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer p && e.getNewDamage()>0 && DIPS.remove(p)!=null)
                p.stopUsingItem();
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e)->forget(e.getEntity()));
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->forget(e.getEntity()));
        events.addListener((PlayerEvent.Clone e)->forget(e.getOriginal()));
    }

    private static void forget(Player player) {
        TRIALS.remove(player);
        DIPS.remove(player);
        PREVIOUS.values().removeIf(r->r.holder.equals(player.getUUID()));
    }

    private FieldSamples(boolean sieve) {
        super(new Properties().durability(sieve?96:160));
        this.sieve=sieve;
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return sieve?material.is(ItemTags.PLANKS):material.is(Wildlife.get(ThermocolorFish.DROP));
    }

    private static Item sample(ItemStack stack) {
        var id=stack.get(SAMPLE.get());
        if (id==null) return null;
        var item=BuiltInRegistries.ITEM.get(id);
        return MATERIALS.contains(item)?item:null;
    }

    static int stage(ItemStack stack) {
        if (!(stack.getItem() instanceof FieldSamples tool)) return 0;
        if (tool.sieve) return sample(stack)==null?0:1;
        return stack.getOrDefault(SHADE.get(),-1)+1;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("hint.miststar."+(sieve?SIEVE:GAUGE)).withStyle(ChatFormatting.GRAY));
        if (stage(stack)==0) return;
        lines.add((sieve?Component.translatable("sieve.miststar.filtered",sample(stack).getDescription())
                :Component.translatable("gauge.miststar.read",stage(stack)-1)).withStyle(ChatFormatting.AQUA));
    }

    // 射线只经过已加载区块，遇到流动水也要停下检查第一层
    private static BlockHitResult trace(Player player,double range,ClipContext.Fluid fluid) {
        var w=player.level();
        var start=player.getEyePosition();
        var end=start.add(player.getLookAngle().scale(range));
        if (!BlockGetter.traverseBlocks(start,end,w,(level,pos)->level.hasChunkAt(pos)?null:Boolean.FALSE,level->Boolean.TRUE))
            return null;
        return w.clip(new ClipContext(start,end,ClipContext.Block.OUTLINE,fluid,player));
    }

    private static BlockPos source(Player player,ItemStack gauge) {
        var w=player.level();
        var hit=trace(player,Math.min(3,player.blockInteractionRange()),ClipContext.Fluid.ANY);
        if (hit==null || hit.getType()!=HitResult.Type.BLOCK) return null;
        var pos=hit.getBlockPos();
        var water=w.getFluidState(pos);
        if (!water.is(FluidTags.WATER) || !water.isSource() || !w.getBlockState(pos).getShape(w,pos).isEmpty()
                || !w.mayInteract(player,pos) || !player.mayUseItemAt(pos,hit.getDirection(),gauge)) return null;
        return pos.immutable();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem()) return InteractionResultHolder.pass(stack);
        if (sieve) {
            if (hand!=InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
            var hit=trace(player,player.blockInteractionRange(),ClipContext.Fluid.NONE);
            if (hit==null || hit.getType()!=HitResult.Type.MISS) return InteractionResultHolder.pass(stack);
            if (player instanceof ServerPlayer p) mark(p,stack);
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
        var pos=source(player,stack);
        if (pos==null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer p && p.isUsingItem()) DIPS.put(p,new Dip(stack,pos));
        return InteractionResultHolder.consume(stack);
    }

    private static boolean ordinary(ItemStack material) {
        return MATERIALS.contains(material.getItem()) && material.getMaxStackSize()==64 && material.getComponentsPatch().isEmpty();
    }

    private static void mark(ServerPlayer p,ItemStack stack) {
        if (p.isShiftKeyDown()) {
            stack.remove(SAMPLE.get());
            TRIALS.remove(p);
            p.displayClientMessage(Component.translatable("sieve.miststar.cleared"),true);
            return;
        }
        var material=p.getOffhandItem();
        if (!ordinary(material)) {
            p.displayClientMessage(Component.translatable("sieve.miststar.sample"),true);
            return;
        }
        var pattern=material.getItem();
        if (sample(stack)!=pattern) {
            if (stack.getDamageValue()+1>=stack.getMaxDamage()) {
                p.displayClientMessage(Component.translatable("sieve.miststar.repair"),true);
                return;
            }
            stack.set(SAMPLE.get(),BuiltInRegistries.ITEM.getKey(pattern));
            stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
        }
        TRIALS.remove(p);
        if (pattern==Items.COBBLESTONE) TRIALS.put(p,new Trial(stack));
        p.displayClientMessage(Component.translatable("sieve.miststar.filtered",material.getHoverName()),true);
    }

    // 只有本人设样的原筛第一次移入副手才起算，换手和过期后不能凭旧标记重开
    private static Trial trial(ServerPlayer p) {
        var attempt=TRIALS.get(p);
        if (attempt==null) return null;
        if (attempt.frame==p.getOffhandItem() && sample(attempt.frame)==Items.COBBLESTONE && p.isAlive() && !p.isSpectator()) {
            if (attempt.until==0) attempt.until=p.tickCount+200;
            if (p.tickCount<attempt.until) return attempt;
        } else if (attempt.until==0 && (p.getMainHandItem()==attempt.frame || p.containerMenu.getCarried()==attempt.frame)) {
            return null;
        }
        TRIALS.remove(p);
        return null;
    }

    private static boolean unowned(ItemEntity drop) {
        if (drop.getTarget()!=null || drop.getOwner()!=null) return false;
        // 投掷者下线时 getOwner 也会返回空，命中样品后再核对保存的投掷者
        var tag=new CompoundTag();
        drop.addAdditionalSaveData(tag);
        return !tag.hasUUID("Thrower");
    }

    private static void skip(ItemEntityPickupEvent.Pre event) {
        if (event.canPickup()!=TriState.DEFAULT || !(event.getPlayer() instanceof ServerPlayer p) || p.isSpectator()) return;
        var frame=p.getOffhandItem();
        if (!(frame.getItem() instanceof FieldSamples tool) || !tool.sieve) return;
        var drop=event.getItemEntity();
        var item=drop.getItem();
        if (drop.hasPickUpDelay() || !ordinary(item) || sample(frame)!=item.getItem() || !unowned(drop)) return;
        event.setCanPickup(TriState.FALSE);
        var attempt=trial(p);
        if (attempt!=null && !attempt.skipped && (p.getInventory().getFreeSlot()!=-1 || p.getInventory().getSlotWithRemainingSpace(item)!=-1))
            attempt.skipped=true;
    }

    private static void pickedUp(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer p)) return;
        var attempt=trial(p);
        if (attempt==null || !attempt.skipped) return;
        var original=event.getOriginalStack();
        if (!original.is(Items.RAW_IRON) && !original.is(Items.RAW_COPPER)) return;
        TRIALS.remove(p);
        Wildlife.award(p,SIEVE);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return sieve?0:20; }

    @Override public void onUseTick(Level level,LivingEntity entity,ItemStack stack,int remaining) {
        if (sieve || !(entity instanceof ServerPlayer p)) return;
        var dip=DIPS.get(p);
        if (!valid(dip,p,stack)) {
            p.stopUsingItem();
            return;
        }
        dip.ticks++;
    }

    private static boolean valid(Dip dip,ServerPlayer p,ItemStack stack) {
        return dip!=null && dip.gauge==stack && p.isAlive() && !p.isSpectator() && p.getUseItem()==stack
                && p.getItemInHand(p.getUsedItemHand())==stack && dip.target.equals(source(p,stack));
    }

    @Override public void onStopUsing(ItemStack stack,LivingEntity entity,int remaining) {
        if (!sieve && entity instanceof ServerPlayer p) DIPS.remove(p);
    }

    @Override public void inventoryTick(ItemStack stack,Level level,Entity owner,int slot,boolean selected) {
        if (!sieve && owner instanceof ServerPlayer p) {
            var last=PREVIOUS.get(stack);
            if (last!=null && !last.holder.equals(p.getUUID())) PREVIOUS.remove(stack);
        }
    }

    @Override public boolean onDroppedByPlayer(ItemStack stack,Player player) {
        if (player instanceof ServerPlayer p) {
            PREVIOUS.remove(stack);
            var attempt=TRIALS.get(p);
            if (attempt!=null && attempt.frame==stack) TRIALS.remove(p);
        }
        return true;
    }

    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity entity) {
        if (sieve || !(entity instanceof ServerPlayer p)) return stack;
        var dip=DIPS.remove(p);
        if (!valid(dip,p,stack) || dip.ticks<20) return stack;
        var biome=level.getBiome(dip.target);
        // 与温鱼游动时的最终色阶一致，活鱼每秒只向目标靠近一档
        int shade=Mth.clamp(Math.round(biome.value().getBaseTemperature()*8),0,8);
        var old=stack.get(SHADE.get());
        stack.set(SHADE.get(),shade);
        p.displayClientMessage(old==null?Component.translatable("gauge.miststar.read",shade)
                :Component.translatable("gauge.miststar.compare",old,shade),true);

        // 读数持久化，连续测量只认本人持有的同一把尺
        var last=PREVIOUS.remove(stack);
        boolean islands=biome.is(DrakeNook.ISLES);
        if (islands || biome.is(CliffBubble.RIVER)) {
            if (last!=null && last.holder.equals(p.getUUID()) && last.islands!=islands && last.shade==shade)
                Wildlife.award(p,GAUGE);
            PREVIOUS.put(stack,new Reading(p.getUUID(),islands,shade));
        }
        stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(p.getUsedItemHand()));
        return stack;
    }
}
