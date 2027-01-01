package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CreativeSources {
    static final String POWER="creative_singularity_generator", COMPUTE="creative_hypermachine";
    static final List<String> IDS=List.of(POWER,COMPUTE);
    private static final DeferredHolder<Block,Source> GENERATOR=Miststar.BLOCKS.register(POWER,()->new Source(false));
    private static final DeferredHolder<Block,Source> HYPERMACHINE=Miststar.BLOCKS.register(COMPUTE,()->new Source(true));
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Unit>> TYPE=TYPES.register("creative_source",
            ()->BlockEntityType.Builder.of(Unit::new,GENERATOR.get(),HYPERMACHINE.get()).build(null));

    static void register(IEventBus bus) {
        Wildlife.item(POWER,()->new BlockItem(GENERATOR.get(),new Item.Properties()));
        Wildlife.item(COMPUTE,()->new BlockItem(HYPERMACHINE.get(),new Item.Properties()));
        TYPES.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,TYPE.get(),(source,side)->source.compute?null:source));
        if (FMLEnvironment.dist.isClient()) {
            NeoForge.EVENT_BUS.addListener(CreativeActivity::tickClock);
            CreativeSourceRenderer.register(bus);
        }
    }

    private static final class Source extends Block implements EntityBlock {
        private final boolean compute;

        Source(boolean compute) {
            super(Properties.of().strength(-1,3600000).sound(SoundType.METAL).noLootTable().noOcclusion()
                    .lightLevel(s->10).pushReaction(PushReaction.BLOCK));
            this.compute=compute;
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            var player=context.getPlayer();
            return player!=null && player.isCreative()?defaultBlockState():null;
        }

        @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.miststar."+(compute?COMPUTE:POWER)).withColor(0x94d9dc));
        }

        @Override public Unit newBlockEntity(BlockPos pos,BlockState state) { return new Unit(pos,state); }

        @Override protected boolean triggerEvent(BlockState state,Level level,BlockPos pos,int event,int data) {
            return CreativeActivity.receive(level,pos,event,data);
        }

        @Override protected void tick(BlockState state,ServerLevel world,BlockPos pos,RandomSource random) {
            if (world.getBlockEntity(pos) instanceof Unit unit) unit.flushActivity(world);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (compute || level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((Unit)entity).supply((ServerLevel)world);
        }
    }

    static final class Unit extends CreativeActivity implements IEnergyStorage {
        final boolean compute;
        private List<BlockCapabilityCache<IEnergyStorage,Direction>> neighbors;
        private int check;

        Unit(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            compute=((Source)state.getBlock()).compute;
        }

        boolean live() {
            return !isRemoved() && level instanceof ServerLevel world && world.getServer().isSameThread()
                    && VaporCloud.loaded(world,worldPosition) && world.getBlockEntity(worldPosition)==this;
        }

        // 管线在电网调度时自行抽取，这里只推送给直连负载，空面和管线等邻居能力变更后再检查
        private void supply(ServerLevel world) {
            if (neighbors==null) {
                neighbors=new ArrayList<>(6);
                for (var side:Direction.values()) {
                    int bit=1<<neighbors.size();
                    check|=bit;
                    neighbors.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK,world,
                            worldPosition.relative(side),side.getOpposite(),()->!isRemoved(),()->check|=bit));
                }
            }
            int pending=check;
            check=0;
            while (pending!=0 && !isRemoved()) {
                int index=Integer.numberOfTrailingZeros(pending);
                pending&=pending-1;
                var cache=neighbors.get(index);
                var target=cache.getCapability();
                if (target==null || target instanceof Unit || !VaporCloud.loaded(world,cache.pos())
                        || world.getBlockEntity(cache.pos()) instanceof ConduitEntity) continue;
                check|=1<<index;
                if (target.canReceive() && !isRemoved() && target.receiveEnergy(Integer.MAX_VALUE,false)>0) delivered();
            }
        }

        @Override public int receiveEnergy(int amount,boolean simulate) { return 0; }
        @Override public boolean canReceive() { return false; }
        @Override public boolean canExtract() { return !compute && !isRemoved(); }
        @Override public int getEnergyStored() { return canExtract()?Integer.MAX_VALUE:0; }
        @Override public int getMaxEnergyStored() { return getEnergyStored(); }
        @Override public int extractEnergy(int amount,boolean simulate) {
            return compute?0:provide(amount,simulate);
        }

        int compute(int requested,boolean simulate) { return compute?provide(requested,simulate):0; }

        private int provide(int amount,boolean simulate) {
            if (amount<=0 || !live()) return 0;
            if (!simulate) delivered();
            return amount;
        }
    }
}
