package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 第 339 章储液罐与第 989、1004 章密封取样、换气罐。两种罐体共用单槽，容量按游戏推演
final class PhaseTank extends Block implements EntityBlock {
    static final String LIQUID="liquid_tank", GAS="gas_tank";
    static final int CAPACITY=16000;
    private static final int[] CAPACITIES={CAPACITY,64000,256000,1024000,4096000};
    static final int TIERS=CAPACITIES.length;
    private static final List<DeferredHolder<Block,PhaseTank>> BLOCKS=blocks();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Vessel>> TYPE=Miststar.ANCHORS.register("phase_tank",()->
            BlockEntityType.Builder.of(Vessel::new,BLOCKS.stream().map(h->h.get()).toArray(Block[]::new)).build(null));
    private static final DeferredRegister.DataComponents DATA=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"miststar");
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<SimpleFluidContent>> CONTENT=DATA.registerComponentType(
            "tank_contents",b->b.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    final boolean gas;
    final int tier;

    private PhaseTank(boolean gas,int tier) {
        super(Properties.of().strength(1.5f,4f).sound(SoundType.METAL).noOcclusion().noLootTable());
        this.gas=gas;
        this.tier=tier;
    }

    static int capacity(int tier) {
        return tier>=0 && tier<TIERS?CAPACITIES[tier]:0;
    }

    static String tank(boolean gas,int tier) {
        String base=gas?GAS:LIQUID;
        return tier==0?base:base+"_"+CAPACITIES[tier]/1000;
    }

    static int tier(ItemStack stack) {
        return stack.getItem() instanceof PhaseTankItem item?item.tier:-1;
    }

    static int tier(BlockState state) {
        return state.getBlock() instanceof PhaseTank tank?tank.tier:-1;
    }

    private static List<DeferredHolder<Block,PhaseTank>> blocks() {
        var result=new ArrayList<DeferredHolder<Block,PhaseTank>>(2*TIERS);
        for (int i=0;i<TIERS;i++) {
            int tier=i;
            for (boolean gas:new boolean[]{false,true})
                result.add(Miststar.BLOCKS.register(tank(gas,tier),()->new PhaseTank(gas,tier)));
        }
        return List.copyOf(result);
    }

    static void register(IEventBus bus) {
        DATA.register(bus);
        for (var block:BLOCKS)
            Wildlife.item(block.getId().getPath(),()->new PhaseTankItem(block.get(),block.get().gas));
        bus.addListener(PhaseTank::capabilities);
        if (ModList.get().isLoaded("mekanism")) MekGasPort.register(bus);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),(vessel,side)->vessel);
        for (var holder:BLOCKS) {
            var tank=holder.get();
            event.registerItem(Capabilities.FluidHandler.ITEM,(stack,ctx)->new Portable(stack,tank.gas,tank.tier),tank.asItem());
        }
    }

    static boolean accepts(boolean gas,FluidStack fluid) {
        return !fluid.isEmpty() && gas==fluid.getFluidType().isLighterThanAir();
    }

    // 档位由注册的罐体决定。复制物品组件不能给低档罐扩容，也不能跨物态转移。
    private static boolean valid(SimpleFluidContent sample,boolean gas,int tier) {
        return sample.isEmpty() || sample.getAmount()<=capacity(tier) && sample.getFluidType().isLighterThanAir()==gas;
    }

    static boolean valid(ItemStack stack) {
        return stack.getCount()==1 && stack.getItem() instanceof PhaseTankItem item
                && valid(stack.getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY),item.gas,item.tier);
    }

    static FluidStack contents(ItemStack stack) {
        return valid(stack)?stack.getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY).copy():FluidStack.EMPTY;
    }

    static ItemStack filled(FluidStack fluid) {
        return filled(fluid,0);
    }

    static ItemStack filled(FluidStack fluid,int tier) {
        if (fluid.isEmpty() || fluid.getAmount()>capacity(tier)) return ItemStack.EMPTY;
        var stack=new ItemStack(Wildlife.get(tank(accepts(true,fluid),tier)));
        setContents(stack,fluid);
        return stack;
    }

    static void setContents(ItemStack stack,FluidStack fluid) {
        if (stack.getCount()!=1 || !(stack.getItem() instanceof PhaseTankItem item)) return;
        if (fluid.isEmpty()) stack.remove(CONTENT.get());
        else if (fluid.getAmount()<=capacity(item.tier) && accepts(item.gas,fluid))
            stack.set(CONTENT.get(),SimpleFluidContent.copyOf(fluid));
    }

    // 方块和物品共用转移规则。每次读都得到副本，模拟不会污染组件或触发同步
    interface Port extends IFluidHandler {
        boolean gas();
        int tier();
        boolean active();
        FluidStack contents();
        void store(FluidStack fluid);

        @Override default int getTanks() { return 1; }
        @Override default int getTankCapacity(int tank) { return tank==0?capacity(tier()):0; }
        @Override default FluidStack getFluidInTank(int tank) {
            return tank==0 && active()?contents():FluidStack.EMPTY;
        }
        @Override default boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && accepts(gas(),fluid);
        }
        @Override default int fill(FluidStack fluid,FluidAction action) {
            if (!active() || !isFluidValid(0,fluid)) return 0;
            var current=contents();
            if (!current.isEmpty() && !FluidStack.isSameFluidSameComponents(current,fluid)) return 0;
            int n=Math.min(getTankCapacity(0)-current.getAmount(),fluid.getAmount());
            if (n<=0) return 0;
            if (action.execute()) store(fluid.copyWithAmount(current.getAmount()+n));
            return n;
        }
        @Override default FluidStack drain(FluidStack fluid,FluidAction action) {
            if (fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid,getFluidInTank(0))) return FluidStack.EMPTY;
            return drain(fluid.getAmount(),action);
        }
        @Override default FluidStack drain(int amount,FluidAction action) {
            if (!active() || amount<=0) return FluidStack.EMPTY;
            var current=contents();
            if (current.isEmpty()) return FluidStack.EMPTY;
            int n=Math.min(amount,current.getAmount());
            if (action.execute()) store(current.copyWithAmount(current.getAmount()-n));
            return current.copyWithAmount(n);
        }
    }

    private record Portable(ItemStack stack,boolean gas,int tier) implements Port,IFluidHandlerItem {
        @Override public ItemStack getContainer() { return stack; }
        @Override public boolean active() { return valid(stack); }
        @Override public FluidStack contents() { return PhaseTank.contents(stack); }
        @Override public void store(FluidStack fluid) { setContents(stack,fluid); }
    }

    static final class Vessel extends BlockEntity implements Port {
        Vessel(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }

        @Override public boolean gas() { return ((PhaseTank)getBlockState().getBlock()).gas; }
        @Override public int tier() { return PhaseTank.tier(getBlockState()); }
        private SimpleFluidContent sample() { return components().getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY); }
        @Override public boolean active() { return !isRemoved() && valid(sample(),gas(),tier()); }
        @Override public FluidStack contents() {
            return active()?sample().copy():FluidStack.EMPTY;
        }

        // BlockItem 放置时已将物品组件移交方块实体。区块保存和更新包都读同一份数据
        @Override public void store(FluidStack fluid) {
            if (!active() || !fluid.isEmpty() && (!accepts(gas(),fluid) || fluid.getAmount()>capacity(tier()))) return;
            setComponents(DataComponentMap.builder().addAll(components())
                    .set(CONTENT.get(),fluid.isEmpty()?null:SimpleFluidContent.copyOf(fluid)).build());
            changed();
        }

        private void changed() {
            setChanged();
            if (level!=null && !level.isClientSide) {
                var state=getBlockState();
                level.sendBlockUpdated(worldPosition,state,state,UPDATE_CLIENTS);
            }
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            // 排空后仍发出非空更新包，客户端才会清除旧液面
            return saveWithId(registries);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        private ItemStack drop() {
            var stack=new ItemStack(getBlockState().getBlock());
            stack.applyComponents(collectComponents());
            return stack;
        }
    }

    @Override public Vessel newBlockEntity(BlockPos pos,BlockState state) { return new Vessel(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof Vessel vessel)) return 0;
        int n=vessel.contents().getAmount();
        return n==0?0:1+14*n/capacity(tier);
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Vessel vessel) vessel.changed();
    }

    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Vessel vessel) return List.of(vessel.drop());
        return List.of(new ItemStack(this));
    }

    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof Vessel vessel
                && !vessel.contents().isEmpty()) popResource(level,pos,vessel.drop());
        return super.playerWillDestroy(level,pos,state,player);
    }

    static Component reading(FluidStack fluid,int tier) {
        var name=fluid.isEmpty()?Component.translatable("hint.miststar.tank_empty"):fluid.getHoverName();
        return Component.translatable("hint.miststar.tank_contents",name,fluid.getAmount(),capacity(tier));
    }

    // 两手都空才读数，主手空、副手拿桶时仍可装卸
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
                                                           Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()
                || !(level.getBlockEntity(pos) instanceof Vessel vessel)) return InteractionResult.PASS;
        if (!level.isClientSide) player.displayClientMessage(reading(vessel.contents(),tier),true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        if (stack.isEmpty() || player.isSecondaryUseActive()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        // 拒绝转移也要吞掉本次右键，以免满桶向相邻格倾倒或手持罐意外落地
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,hit.getDirection(),stack)
                || !(level.getBlockEntity(pos) instanceof Vessel vessel)) return ItemInteractionResult.CONSUME;
        boolean pour=false;
        for (int i=0;i<container.getTanks();i++) {
            if (!container.getFluidInTank(i).isEmpty()) {
                pour=true;
                break;
            }
        }
        // 普通桶无法携带任意流体组件。仅在装桶后能原样读回时取出
        if (!pour && stack.is(Items.BUCKET)) {
            var sample=vessel.contents();
            if (sample.isEmpty() || gas) return ItemInteractionResult.CONSUME;
            if (!sample.isComponentsPatchEmpty() && FluidUtil.getFluidContained(FluidUtil.getFilledBucket(sample))
                    .filter(f->FluidStack.isSameFluidSameComponents(sample,f)).isEmpty()) return ItemInteractionResult.CONSUME;
        }
        int limit=capacity(tier);
        var result=pour?FluidUtil.tryEmptyContainer(stack,vessel,limit,player,true)
                :FluidUtil.tryFillContainer(stack,vessel,limit,player,true);
        if (result.isSuccess()) {
            if (!pour || !player.hasInfiniteMaterials())
                player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result.getResult()));
            level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        }
        return ItemInteractionResult.CONSUME;
    }
}
