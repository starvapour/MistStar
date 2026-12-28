package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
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
    static final DirectionProperty FACING=HorizontalDirectionalBlock.FACING;
    private static final VoxelShape BOTTLE=box(2.5,0,2.5,13.5,16,13.5);
    private static final VoxelShape TANK=box(2,0,2,14,16,14);
    private static final Direction[] SIDES={Direction.DOWN,Direction.UP};
    private static final int[] CAPACITIES={CAPACITY,CAPACITY,64000,256000,1024000,4096000};
    // mB/t，分别对应 Mekanism 机械管道和加压管道四档的默认抽取量。
    private static final int[] LIQUID_RATES={0,0,250,1000,8000,32000};
    private static final int[] GAS_RATES={0,0,750,2000,64000,256000};
    private static final boolean MEK=ModList.get().isLoaded("mekanism");
    static final int TIERS=CAPACITIES.length;
    private static final List<DeferredHolder<Block,PhaseTank>> BLOCKS=blocks();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Vessel>> TYPE=Miststar.ANCHORS.register("phase_tank",()->
            BlockEntityType.Builder.of(Vessel::new,BLOCKS.stream().map(h->h.get()).toArray(Block[]::new)).build(null));
    private static final DeferredRegister.DataComponents DATA=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"miststar");
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<SimpleFluidContent>> CONTENT=DATA.registerComponentType(
            "tank_contents",b->b.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> PORTS=DATA.registerComponentType(
            "tank_ports",b->b.persistent(Codec.intRange(0,63)).networkSynchronized(ByteBufCodecs.VAR_INT));

    enum Mode {
        BOTH, INPUT, OUTPUT, OFF, PULL, PUSH;

        static final Mode[] ALL=values();

        boolean input() { return this==BOTH || this==INPUT || this==PULL; }
        boolean output() { return this==BOTH || this==OUTPUT || this==PUSH; }
        boolean available(int tier) { return tier>=3 || tier==2 && this!=PULL && this!=PUSH; }
        int color() {
            return switch (this) {
                case INPUT, PULL -> 0xff409cff;
                case OUTPUT, PUSH -> 0xffff9335;
                case BOTH -> 0xffd5e6ed;
                case OFF -> 0xff808e99;
            };
        }

        Mode next(int tier) {
            return ALL[(ordinal()+1)%(tier==2?4:ALL.length)];
        }

        Component label() {
            return Component.translatable("hint.miststar.tank_port."+name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    final boolean gas;
    final int tier;

    private PhaseTank(boolean gas,int tier) {
        super(Properties.of().strength(1.5f,4f).sound(tier==0?SoundType.WOOD:tier==1?SoundType.STONE:SoundType.METAL)
                .noOcclusion().noLootTable().lightLevel(state->MachineLight.idle(tier)));
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.SOUTH));
        this.gas=gas;
        this.tier=tier;
    }

    @Override public boolean hasDynamicLightEmission(BlockState state) { return true; }

    @Override public int getLightEmission(BlockState state,BlockGetter world,BlockPos pos) {
        return MachineLight.read(state,world,pos);
    }

    static int capacity(int tier) {
        return tier>=0 && tier<TIERS?CAPACITIES[tier]:0;
    }

    static String tank(boolean gas,int tier) {
        String base=gas?GAS:LIQUID;
        return tier==0?base+"_wood":tier==1?base:base+"_"+CAPACITIES[tier]/1000;
    }

    static int rate(boolean gas,int tier) {
        return (gas?GAS_RATES:LIQUID_RATES)[tier];
    }

    private static boolean end(Direction side) {
        return side==Direction.UP || side==Direction.DOWN;
    }

    private static Mode mode(int tier,int ports,Direction side) {
        if (tier<2 || !end(side)) return Mode.OFF;
        int index=(ports>>(side==Direction.UP?3:0))&7;
        return index<Mode.ALL.length && Mode.ALL[index].available(tier)?Mode.ALL[index]:Mode.OFF;
    }

    static Mode mode(ItemStack stack,Direction side) {
        return mode(tier(stack),stack.getOrDefault(PORTS.get(),0),side);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState state,Rotation rotation) {
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }

    @Override protected BlockState mirror(BlockState state,Mirror mirror) {
        return state.setValue(FACING,mirror.mirror(state.getValue(FACING)));
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return gas?BOTTLE:TANK;
    }

    static int tier(ItemStack stack) {
        return stack.getItem() instanceof PhaseTankItem item?item.tier:-1;
    }

    static int tier(BlockState state) {
        return state.getBlock() instanceof PhaseTank tank?tank.tier:-1;
    }

    static int toolTier(BlockState state) { return tier(state); }

    static ItemStack pack(BlockState state,BlockEntity entity) {
        if (!(entity instanceof Vessel vessel) || vessel.getBlockState()!=state || vessel.getLevel()==null || !vessel.active())
            return ItemStack.EMPTY;
        return vessel.drop();
    }

    static boolean upgrade(ItemStack source,ItemStack result) {
        if (!valid(source) || !valid(result) || tier(result)!=tier(source)+1
                || PhaseTankItem.isGasTank(source)!=PhaseTankItem.isGasTank(result)) return false;
        // 从原罐实际可用的上下端口重建设置，木石罐升级后启用新罐默认端口
        if (tier(source)>=2) {
            int ports=mode(source,Direction.DOWN).ordinal() | mode(source,Direction.UP).ordinal()<<3;
            if (ports!=0) result.set(PORTS.get(),ports);
        }
        setContents(result,contents(source));
        return true;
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
        Wildlife.item("wood_ingot",()->new Item(new Item.Properties()));
        for (var block:BLOCKS)
            Wildlife.item(block.getId().getPath(),()->new PhaseTankItem(block.get(),block.get().gas));
        bus.addListener(PhaseTank::capabilities);
        if (MEK) MekGasPort.register(bus);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),Vessel::port);
        for (var holder:BLOCKS) {
            var tank=holder.get();
            event.registerItem(Capabilities.FluidHandler.ITEM,(stack,ctx)->new Portable(stack,tank.gas,tank.tier),tank.asItem());
        }
    }

    static boolean accepts(boolean gas,FluidStack fluid) {
        return !fluid.isEmpty() && gas==fluid.getFluidType().isLighterThanAir();
    }

    static boolean allowsTemperature(int tier,int kelvin) {
        return tier>0 || kelvin<373;
    }

    static boolean accepts(boolean gas,int tier,FluidStack fluid) {
        return accepts(gas,fluid) && allowsTemperature(tier,fluid.getFluidType().getTemperature(fluid));
    }

    // 复制物品组件不能给低档罐扩容或绕过温度和物态限制
    private static boolean valid(SimpleFluidContent sample,boolean gas,int tier) {
        return sample.isEmpty() || sample.getAmount()<=capacity(tier) && sample.getFluidType().isLighterThanAir()==gas
                && (tier!=0 || accepts(gas,tier,sample.copy()));
    }

    static boolean valid(ItemStack stack) {
        return stack.getCount()==1 && stack.getItem() instanceof PhaseTankItem item
                && valid(stack.getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY),item.gas,item.tier);
    }

    static FluidStack contents(ItemStack stack) {
        return valid(stack)?stack.getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY).copy():FluidStack.EMPTY;
    }

    static ItemStack filled(FluidStack fluid) {
        return filled(fluid,1);
    }

    static ItemStack filled(FluidStack fluid,int tier) {
        if (fluid.isEmpty() || fluid.getAmount()>capacity(tier)) return ItemStack.EMPTY;
        boolean gas=accepts(true,fluid);
        if (!accepts(gas,tier,fluid)) return ItemStack.EMPTY;
        var stack=new ItemStack(Wildlife.get(tank(gas,tier)));
        setContents(stack,fluid);
        return stack;
    }

    static void setContents(ItemStack stack,FluidStack fluid) {
        if (stack.getCount()!=1 || !(stack.getItem() instanceof PhaseTankItem item)) return;
        if (fluid.isEmpty()) stack.remove(CONTENT.get());
        else if (fluid.getAmount()<=capacity(item.tier) && accepts(item.gas,item.tier,fluid))
            stack.set(CONTENT.get(),SimpleFluidContent.copyOf(fluid));
    }

    // 方块和物品共用转移规则。每次读都得到副本，模拟不会污染组件或触发同步
    interface Port extends IFluidHandler {
        boolean gas();
        int tier();
        boolean active();
        default boolean canInput() { return true; }
        default boolean canOutput() { return true; }
        default int allowance(int amount,FluidAction action) { return amount; }
        default boolean serverSide() { return true; }
        FluidStack contents();
        void store(FluidStack fluid);

        @Override default int getTanks() { return 1; }
        @Override default int getTankCapacity(int tank) { return tank==0?capacity(tier()):0; }
        @Override default FluidStack getFluidInTank(int tank) {
            return tank==0 && active()?contents():FluidStack.EMPTY;
        }
        @Override default boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && canInput() && accepts(gas(),tier(),fluid);
        }
        @Override default int fill(FluidStack fluid,FluidAction action) {
            if (!active() || !isFluidValid(0,fluid) || action.execute() && !serverSide()) return 0;
            var current=contents();
            if (!current.isEmpty() && !FluidStack.isSameFluidSameComponents(current,fluid)) return 0;
            int n=Math.min(getTankCapacity(0)-current.getAmount(),fluid.getAmount());
            if (n>0) n=allowance(n,action);
            if (n<=0) return 0;
            if (action.execute()) store(fluid.copyWithAmount(current.getAmount()+n));
            return n;
        }
        @Override default FluidStack drain(FluidStack fluid,FluidAction action) {
            if (fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid,getFluidInTank(0))) return FluidStack.EMPTY;
            return drain(fluid.getAmount(),action);
        }
        @Override default FluidStack drain(int amount,FluidAction action) {
            if (!active() || !canOutput() || amount<=0 || action.execute() && !serverSide()) return FluidStack.EMPTY;
            var current=contents();
            if (current.isEmpty()) return FluidStack.EMPTY;
            int n=allowance(Math.min(amount,current.getAmount()),action);
            if (n<=0) return FluidStack.EMPTY;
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

    // 缓存端口每次访问都复核当前模式，关闭后旧引用也不能继续输送
    private record Face(Vessel vessel,Direction side) implements Port {
        @Override public boolean gas() { return vessel.gas(); }
        @Override public int tier() { return vessel.tier(); }
        @Override public boolean active() { return vessel.active() && vessel.mode(side)!=Mode.OFF; }
        @Override public boolean serverSide() { return vessel.getLevel()!=null && !vessel.getLevel().isClientSide; }
        @Override public boolean canInput() { return vessel.mode(side).input(); }
        @Override public boolean canOutput() { return vessel.mode(side).output(); }
        @Override public int allowance(int amount,FluidAction action) {
            int accepted=Math.min(amount,vessel.remaining());
            if (action.execute()) vessel.used+=accepted;
            return accepted;
        }
        @Override public FluidStack contents() { return vessel.contents(); }
        @Override public void store(FluidStack fluid) { vessel.store(fluid); }
    }

    static final class Vessel extends MachineLight implements Port {
        private int cursor;
        private long flowTick=Long.MIN_VALUE;
        private int used;
        Vessel(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }

        @Override public boolean gas() { return ((PhaseTank)getBlockState().getBlock()).gas; }
        @Override public int tier() { return PhaseTank.tier(getBlockState()); }
        private SimpleFluidContent sample() { return components().getOrDefault(CONTENT.get(),SimpleFluidContent.EMPTY); }
        @Override public boolean active() { return !isRemoved() && valid(sample(),gas(),tier()); }
        @Override public FluidStack contents() {
            return active()?sample().copy():FluidStack.EMPTY;
        }

        @Override int emission() { return fluid(contents()); }

        // 两端、两种能力、主动和被动共用一份额度。手动装桶直接访问容器。
        private int remaining() {
            if (level==null) return 0;
            long now=level.getGameTime();
            if (flowTick!=now) {
                flowTick=now;
                used=0;
            }
            return rate(gas(),tier())-used;
        }

        Mode mode(Direction side) {
            return PhaseTank.mode(tier(),components().getOrDefault(PORTS.get(),0),side);
        }

        void setMode(Direction side,Mode mode) {
            if (!end(side) || !mode.available(tier()) || mode==mode(side)) return;
            int shift=side==Direction.UP?3:0;
            int ports=(components().getOrDefault(PORTS.get(),0)&~(7<<shift)) | mode.ordinal()<<shift;
            setComponents(DataComponentMap.builder().addAll(components())
                    .set(PORTS.get(),ports==0?null:ports).build());
            if (level!=null) invalidateCapabilities();
            changed();
        }

        private Port port(Direction side) {
            return mode(side)==Mode.OFF?null:new Face(this,side);
        }

        // 所有主动端口共用单罐流量，下一轮从最后成功输送面的下一面开始
        void transfer() {
            if (level==null || level.isClientSide || tier()<3 || !active() || !components().has(PORTS.get())) return;
            int first=cursor;
            for (int i=0;i<SIDES.length;i++) {
                int remaining=remaining();
                if (remaining<=0) break;
                int index=(first+i)%SIDES.length;
                var side=SIDES[index];
                var mode=mode(side);
                if (mode!=Mode.PULL && mode!=Mode.PUSH) continue;
                boolean pull=mode==Mode.PULL;
                if (pull?sample().getAmount()>=capacity(tier()):sample().isEmpty()) continue;
                var neighbor=worldPosition.relative(side);
                if (!level.hasChunkAt(neighbor)) continue;
                var opposite=side.getOpposite();
                var target=level.getCapability(Capabilities.FluidHandler.BLOCK,neighbor,opposite);
                int moved=0;
                // 邻机回调可能再次请求本罐的接口，先预留，再按实际成功量结算。
                used+=remaining;
                try {
                    if (target!=null) {
                        if (!pull) moved=FluidUtil.tryFluidTransfer(target,this,remaining,true).getAmount();
                        else if (sample().isEmpty()) moved=FluidUtil.tryFluidTransfer(this,target,remaining,true).getAmount();
                        else moved=FluidUtil.tryFluidTransfer(this,target,contents().copyWithAmount(remaining),true).getAmount();
                    }
                    if (moved==0 && gas() && MEK && !(target instanceof Face))
                        moved=MekGasPort.transfer(this,neighbor,opposite,pull,remaining);
                } finally {
                    used-=remaining-moved;
                }
                if (moved>0) cursor=(index+1)%SIDES.length;
            }
        }

        // 方块与手持物品共用内容和端口组件
        @Override public void store(FluidStack fluid) {
            if (!active() || !fluid.isEmpty() && (!accepts(gas(),tier(),fluid) || fluid.getAmount()>capacity(tier()))) return;
            int previous=sample().getAmount();
            setComponents(DataComponentMap.builder().addAll(components())
                    .set(CONTENT.get(),fluid.isEmpty()?null:SimpleFluidContent.copyOf(fluid)).build());
            changed();
            if (level!=null && !level.isClientSide && signal(previous,tier())!=signal(fluid.getAmount(),tier()))
                level.updateNeighbourForOutputSignal(worldPosition,getBlockState().getBlock());
        }

        private void changed() {
            setChanged();
            updateLight(true);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            // 排空后仍发出非空更新包，客户端才会清除旧液面
            return withLight(saveWithId(registries));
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

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        if (level.isClientSide || tier<3 || type!=TYPE.get()) return null;
        return (world,pos,block,entity)->{
            if (entity instanceof Vessel vessel) vessel.transfer();
        };
    }

    @Override public Vessel newBlockEntity(BlockPos pos,BlockState state) { return new Vessel(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof Vessel vessel)) return 0;
        return signal(vessel.contents().getAmount(),tier);
    }

    private static int signal(int n,int tier) {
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

    // 侧壁只负责设置。两手都空才读数，主手空、副手拿桶时仍可装卸。
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
                                                           Player player,BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Vessel vessel)) return InteractionResult.PASS;
        if (tier>=2 && !end(hit.getDirection()) && !player.isSecondaryUseActive()) {
            if (!level.isClientSide) TankPortMenu.open(player,vessel);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            var face=hit.getDirection();
            if (tier>=2 && end(face) && player.isSecondaryUseActive() && player.mayBuild() && !player.isSpectator()
                    && level.mayInteract(player,pos) && player.mayUseItemAt(pos,face,ItemStack.EMPTY)) {
                vessel.setMode(face,vessel.mode(face).next(tier));
                level.gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
            }
            var reading=reading(vessel.contents(),tier);
            if (tier>=2 && end(face)) reading=Component.translatable("hint.miststar.tank_face",reading,
                    Component.translatable("hint.miststar.tank_side."+face.getName()),vessel.mode(face).label());
            player.displayClientMessage(reading,true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        if (stack.isEmpty() || player.isSecondaryUseActive()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        // 拒绝转移也要吞掉本次右键，以免满桶向相邻格倾倒或手持罐意外落地
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!end(hit.getDirection()) || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,hit.getDirection(),stack)
                || !(level.getBlockEntity(pos) instanceof Vessel vessel)) return ItemInteractionResult.CONSUME;
        boolean pour=false;
        for (int i=0;i<container.getTanks();i++) {
            if (!container.getFluidInTank(i).isEmpty()) {
                pour=true;
                break;
            }
        }
        if (tier>=2) {
            var mode=vessel.mode(hit.getDirection());
            if (pour?!mode.input():!mode.output()) return ItemInteractionResult.CONSUME;
        }
        if (!pour && stack.getItem() instanceof PhaseTankItem tank && tank.burnFrom(player,stack,vessel))
            return ItemInteractionResult.CONSUME;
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
