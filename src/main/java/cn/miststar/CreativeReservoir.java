package cn.miststar;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CreativeReservoir extends Block implements EntityBlock {
    static final String FLUID="creative_fluid_tank",GAS="creative_gas_tank";
    static final List<String> IDS=List.of(FLUID,GAS);
    private static final DeferredHolder<Block,CreativeReservoir> LIQUID_BLOCK=Miststar.BLOCKS.register(FLUID,()->new CreativeReservoir(false));
    private static final DeferredHolder<Block,CreativeReservoir> GAS_BLOCK=Miststar.BLOCKS.register(GAS,()->new CreativeReservoir(true));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Unit>> TYPE=Miststar.ANCHORS.register("creative_reservoir",
            ()->BlockEntityType.Builder.of(Unit::new,LIQUID_BLOCK.get(),GAS_BLOCK.get()).build(null));
    private final boolean gas;

    static void register(IEventBus bus) {
        Wildlife.item(FLUID,()->new BlockItem(LIQUID_BLOCK.get(),new Item.Properties()));
        Wildlife.item(GAS,()->new BlockItem(GAS_BLOCK.get(),new Item.Properties()));
        bus.addListener((RegisterCapabilitiesEvent event)->event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,TYPE.get(),(unit,side)->unit));
        if (FMLEnvironment.dist.isClient()) CreativeReservoirRenderer.register(bus);
    }

    private CreativeReservoir(boolean gas) {
        super(Properties.of().strength(-1,3600000).sound(SoundType.METAL).noLootTable().noOcclusion()
                .lightLevel(s->10).pushReaction(PushReaction.BLOCK));
        this.gas=gas;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var player=context.getPlayer();
        return player!=null && player.isCreative()?defaultBlockState():null;
    }

    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar."+(gas?GAS:FLUID)).withColor(0x94d9dc));
    }

    @Override public Unit newBlockEntity(BlockPos pos,BlockState state) { return new Unit(pos,state); }

    @Override protected boolean triggerEvent(BlockState state,Level level,BlockPos pos,int event,int data) {
        return CreativeActivity.receive(level,pos,event,data);
    }

    @Override protected void tick(BlockState state,ServerLevel world,BlockPos pos,RandomSource random) {
        if (world.getBlockEntity(pos) instanceof Unit unit) {
            unit.supply(world);
            unit.flushActivity(world);
        }
    }

    private static boolean allowed(Player player,Level level,BlockPos pos,BlockHitResult hit,ItemStack stack) {
        return player.mayBuild() && !player.isSpectator() && level.mayInteract(player,pos)
                && player.mayUseItemAt(pos,hit.getDirection(),stack);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Unit unit) {
            if (!player.isSecondaryUseActive()) unit.describe(player);
            else if (!player.isCreative()) player.displayClientMessage(Component.translatable("hint.miststar.reservoir_creative"),true);
            else if (allowed(player,level,pos,hit,ItemStack.EMPTY) && unit.setSample(FluidStack.EMPTY)) {
                player.displayClientMessage(Component.translatable("hint.miststar.reservoir_clear"),true);
                level.gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level world,BlockPos pos,
                                                         Player player,InteractionHand hand,BlockHitResult hit) {
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (world.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!allowed(player,world,pos,hit,stack) || !(world.getBlockEntity(pos) instanceof Unit unit))
            return ItemInteractionResult.CONSUME;
        // 先区分装入和取出，拒绝的桶不能继续向相邻方块倾倒
        for (int i=0;i<container.getTanks();i++) {
            var fluid=container.getFluidInTank(i);
            if (fluid.isEmpty()) continue;
            if (!PhaseTank.accepts(gas,fluid))
                player.displayClientMessage(Component.translatable("hint.miststar.reservoir_phase"),true);
            else if (unit.same(fluid)) player.displayClientMessage(Component.translatable("hint.miststar.reservoir_locked"),true);
            else {
                var result=FluidUtil.tryEmptyContainer(stack,unit,Integer.MAX_VALUE,player,true);
                if (result.isSuccess()) {
                    if (!player.hasInfiniteMaterials())
                        player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result.getResult()));
                    world.gameEvent(player,GameEvent.FLUID_PLACE,pos);
                    unit.describe(player);
                } else player.displayClientMessage(Component.translatable("hint.miststar.reservoir_container"),true);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (unit.sample.isEmpty()) unit.describe(player);
        else if (!unit.fillContainer(stack,player,hand))
            player.displayClientMessage(Component.translatable("hint.miststar.reservoir_container"),true);
        return ItemInteractionResult.CONSUME;
    }

    static final class Unit extends CreativeActivity implements IFluidHandler {
        private static final int UNLIMITED=Integer.MAX_VALUE;
        private static final ThreadLocal<Unit> SENDING=new ThreadLocal<>();
        private record Outlet(BlockCapabilityCache<IFluidHandler,Direction> fluid,BooleanSupplier chemical) {}
        final boolean gas;
        private FluidStack sample=FluidStack.EMPTY;
        private Outlet[] outlets;
        private int pending;

        Unit(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            gas=((CreativeReservoir)state.getBlock()).gas;
        }

        FluidStack sample() { return sample.copy(); }
        private boolean same(FluidStack fluid) { return FluidStack.isSameFluidSameComponents(sample,fluid); }
        private boolean live() {
            return !isRemoved() && level instanceof ServerLevel world && world.getServer().isSameThread()
                    && VaporCloud.loaded(world,worldPosition) && world.getBlockEntity(worldPosition)==this;
        }

        private void describe(Player player) {
            player.displayClientMessage(sample.isEmpty()?Component.translatable("hint.miststar.tank_empty")
                    :Component.translatable("hint.miststar.reservoir_sample",sample.getHoverName()),true);
        }

        // 取出后的容器必须能原样读回介质及组分，普通桶不能把带组分样品变成清水
        private boolean fillContainer(ItemStack stack,Player player,InteractionHand hand) {
            if (gas && stack.is(Items.BUCKET)) return false;
            // 无限源无需扣减，先在容器副本上完成试装，确认能保留样品全部组分后才算交付
            var result=FluidUtil.tryFillContainer(stack,this,UNLIMITED,null,false);
            if (!result.isSuccess() || FluidUtil.getFluidContained(result.getResult()).filter(this::same).isEmpty()) return false;
            // 原版创造模式不会发放重复的成品桶，满背包时也不会掉落一份
            if (player.hasInfiniteMaterials() && (player.getInventory().contains(result.getResult())
                    || player.getInventory().getFreeSlot()<0)) return true;
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result.getResult()));
            delivered();
            var sound=sample.getFluidType().getSound(sample,SoundActions.BUCKET_FILL);
            if (sound!=null) level.playSound(null,player.getX(),player.getY()+.5,player.getZ(),sound,SoundSource.BLOCKS,1,1);
            level.gameEvent(player,GameEvent.FLUID_PICKUP,worldPosition);
            return true;
        }

        boolean setSample(FluidStack incoming) {
            if (!live() || same(incoming) || !incoming.isEmpty() && !PhaseTank.accepts(gas,incoming)) return false;
            sample=incoming.isEmpty()?FluidStack.EMPTY:incoming.copyWithAmount(1);
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            if (sample.isEmpty()) outlets=null;
            else schedule();
            return true;
        }

        private void schedule() { level.scheduleTick(worldPosition,getBlockState().getBlock(),1); }

        @Override public void onLoad() {
            super.onLoad();
            if (!level.isClientSide && !sample.isEmpty()) schedule();
        }

        private void connect(ServerLevel world) {
            var faces=Direction.values();
            outlets=new Outlet[faces.length];
            pending=(1<<faces.length)-1;
            for (var side:faces) {
                int index=side.ordinal();
                var pos=worldPosition.relative(side);
                var face=side.getOpposite();
                Runnable changed=()->pending|=1<<index;
                var fluid=BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK,world,pos,face,()->!isRemoved(),changed);
                outlets[index]=new Outlet(fluid,gas && Conduits.MEK?MekGasPort.outlet(this,world,pos,face,changed):null);
            }
        }

        // 空罐不排程，空面等邻接能力变化后再查，主动推送经过管网时不能改写另一只创造罐的样品
        private void supply(ServerLevel world) {
            if (sample.isEmpty()) return;
            if (outlets==null) connect(world);
            int work=pending;
            pending=0;
            if (work!=0) {
                SENDING.set(this);
                try {
                    while (work!=0 && !isRemoved() && !sample.isEmpty()) {
                        int index=Integer.numberOfTrailingZeros(work);
                        work&=work-1;
                        var outlet=outlets[index];
                        var target=outlet.fluid.getCapability();
                        if (target instanceof Unit) continue;
                        if (target!=null) {
                            pending|=1<<index;
                            if (target.fill(sample.copyWithAmount(UNLIMITED),FluidAction.EXECUTE)>0) {
                                delivered();
                                continue;
                            }
                        }
                        if (outlet.chemical!=null && outlet.chemical.getAsBoolean()) pending|=1<<index;
                    }
                } finally { SENDING.remove(); }
            }
            if (!isRemoved() && !sample.isEmpty()) schedule();
        }

        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank==0 && !isRemoved()?UNLIMITED:0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && !isRemoved() && !sample.isEmpty()?sample.copyWithAmount(UNLIMITED):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && !isRemoved() && PhaseTank.accepts(gas,fluid);
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            if (!isFluidValid(0,fluid) || same(fluid) || SENDING.get()!=null) return 0;
            return action.simulate() || setSample(fluid)?fluid.getAmount():0;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
            return same(fluid)?drain(fluid.getAmount(),action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            if (amount<=0 || sample.isEmpty() || isRemoved() || action.execute() && !live()) return FluidStack.EMPTY;
            if (action.execute()) delivered();
            return sample.copyWithAmount(amount);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            tag.put("Sample",sample.saveOptional(lookup));
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            var saved=FluidStack.parseOptional(lookup,tag.getCompound("Sample"));
            sample=PhaseTank.accepts(gas,saved)?saved.copyWithAmount(1):FluidStack.EMPTY;
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }
}
