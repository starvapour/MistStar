package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

final class ResearchNode extends BlockEntity {
    private BlockPos origin;
    private boolean tank,ruptured;
    private Direction port;
    private final String part;
    private Energy source;
    private Hydrogen inlet;

    ResearchNode(BlockPos pos,BlockState state) {
        super(Research.NODE.get(),pos,state);
        part=Research.id(state.getBlock());
    }

    boolean belongs(BlockPos pos) { return pos.equals(origin); }
    BlockPos origin() { return origin; }
    boolean tank() { return tank; }

    private boolean pendingRupture() {
        return tank && origin!=null && level instanceof ServerLevel world
                && ColliderCleanup.get(world).pendingRupture(worldPosition,origin,getBlockState().getValue(Research.FACING));
    }

    boolean chargedTrap() {
        if (ruptured) return true;
        if (!tank) return false;
        var core=owner();
        return core!=null && core.chargedTrap() || pendingRupture()
                || origin!=null && level instanceof ServerLevel world
                && ColliderCleanup.get(world).charged(origin,getBlockState().getValue(Research.FACING));
    }

    // 仅在销毁时调用，延迟清除的旧件不再触发同位置新主控的拆卸
    void rupture() {
        ruptured=true;
        origin=null;
    }

    ResearchCore owner() {
        if (origin==null || level==null || isRemoved() || !VaporCloud.loaded(level,origin)) return null;
        return level.getBlockEntity(origin) instanceof ResearchCore core && !core.isRemoved()?core:null;
    }

    boolean free(ResearchCore core) {
        if (!core.online() && pendingRupture()) return false;
        if (origin==null || belongs(core.getBlockPos())) return true;
        if (!VaporCloud.loaded(level,origin)) return false;
        var previous=owner();
        return previous==null || !previous.formed();
    }

    void bind(ResearchCore core,Direction side,boolean initial) {
        var current=getBlockState();
        if (belongs(core.getBlockPos()) && tank==core.tank() && port==side && current.getValue(Research.FORMED)
                && current.getValue(Research.FACING)==core.facing()) {
            if (initial) reconnect(side);
            return;
        }
        origin=core.getBlockPos();
        tank=core.tank();
        port=side;
        update(current.setValue(Research.FORMED,true).setValue(Research.FACING,core.facing()));
    }

    void clear() {
        var old=port;
        origin=null;
        tank=false;
        port=null;
        update(getBlockState().setValue(Research.FORMED,false));
        reconnect(old);
    }

    private void update(BlockState state) {
        source=null;
        inlet=null;
        setChanged();
        if (!level.setBlock(worldPosition,state,Block.UPDATE_CLIENTS))
            level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        reconnect(port);
    }

    private void reconnect(Direction side) {
        if (side==null) return;
        level.invalidateCapabilities(worldPosition);
        var next=worldPosition.relative(side);
        if (VaporCloud.loaded(level,next) && level.getBlockEntity(next) instanceof ConduitEntity pipe)
            pipe.markNetwork();
    }

    // 拆卸时不强载远端。稍后加载的部件自行检查已撤去的控制台
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel && origin!=null) level.scheduleTick(worldPosition,getBlockState().getBlock(),2);
    }

    void check() {
        if (origin==null) return;
        if (pendingRupture() && level instanceof ServerLevel world) {
            ColliderCleanup.get(world).flush(world,new ChunkPos(worldPosition));
            return;
        }
        if (!VaporCloud.loaded(level,origin)) {
            level.scheduleTick(worldPosition,getBlockState().getBlock(),100);
            return;
        }
        var core=owner();
        if (core==null || !core.formed()) clear();
    }

    private boolean accepts(Direction face,String id) {
        return port!=null && port==face && part.equals(id) && getBlockState().getValue(Research.FORMED);
    }

    // 对撞室背面的同步器负责送出记录盘，只有四角的同步器接入算力网络
    boolean dataPlate() {
        if (tank || origin==null || !part.equals(ResearchPlan.DATA_PORT.id()) || !getBlockState().getValue(Research.FORMED))
            return false;
        var facing=getBlockState().getValue(Research.FACING);
        return worldPosition.equals(ResearchPlan.pos(origin,facing,false,ResearchPlan.DATA_PORT));
    }

    boolean dataPort(Direction side) { return accepts(side,ResearchPlan.DATA_PORT.id()) && dataPlate(); }
    boolean compute(Direction side) { return accepts(side,"beam_synchronizer") && !dataPlate(); }

    IItemHandler items(Direction side) {
        if (!dataPort(side)) return null;
        var core=owner();
        return core==null || core.tank()?null:core.output.port(this);
    }

    IEnergyStorage energy(Direction side) {
        if (!accepts(side,"vacuum_feedthrough") && !accepts(side,"pulse_power_supply")) return null;
        var core=owner();
        if (core==null || !core.online()) return null;
        if (source==null || source.core()!=core) source=new Energy(this,core);
        return source;
    }

    IFluidHandler gas(Direction side) {
        if (!accepts(side,"beam_injector")) return null;
        var core=owner();
        if (core==null || !core.online()) return null;
        if (inlet==null || inlet.core()!=core) inlet=new Hydrogen(this,core);
        return inlet;
    }

    boolean particle(Direction side) { return accepts(side,"vacuum_beam_tube"); }

    private record Energy(ResearchNode node,ResearchCore core) implements IEnergyStorage {
        @Override public boolean canReceive() { return node.source==this && node.owner()==core && core.online(); }
        @Override public boolean canExtract() { return false; }
        @Override public int receiveEnergy(int max,boolean simulate) {
            return max>0 && canReceive()?core.receive(max,simulate,node.getBlockPos().relative(node.port)):0;
        }
        @Override public int extractEnergy(int max,boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return canReceive()?core.energy:0; }
        @Override public int getMaxEnergyStored() { return canReceive()?core.capacity():0; }
    }

    record Hydrogen(ResearchNode node,ResearchCore core) implements IFluidHandler {
        private boolean open() { return node.inlet==this && node.owner()==core && core.online(); }

        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank==0 && open()?ResearchCore.GAS_CAP:0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && open() && core.hydrogen>0?new FluidStack(ReactorGases.hydrogen(),core.hydrogen):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            return tank==0 && !sample.isEmpty() && sample.is(ReactorGases.hydrogen()) && sample.isComponentsPatchEmpty() && open();
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            if (!isFluidValid(0,sample)) return 0;
            int n=Math.min(sample.getAmount(),ResearchCore.GAS_CAP-core.hydrogen);
            if (n>0 && action.execute()) {
                core.hydrogen+=n;
                core.setChanged();
            }
            return n;
        }
        @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) { return FluidStack.EMPTY; }
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        saveOrigin(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        origin=tag.contains("ResearchCore")?BlockPos.of(tag.getLong("ResearchCore")):null;
        tank=origin!=null && (tag.contains("TrapPart")?tag.getBoolean("TrapPart"):matchesTrap());
        port=tag.contains("ResearchPort")?Direction.from3DDataValue(tag.getInt("ResearchPort")):null;
    }

    private boolean matchesTrap() {
        var face=getBlockState().getValue(Research.FACING);
        for (var entry:ResearchPlan.layout(true))
            if (entry.id().equals(part) && ResearchPlan.pos(origin,face,true,entry).equals(worldPosition)) return true;
        return false;
    }

    private void saveOrigin(CompoundTag tag) {
        if (origin==null) return;
        tag.putLong("ResearchCore",origin.asLong());
        tag.putBoolean("TrapPart",tank);
        if (port!=null) tag.putInt("ResearchPort",port.get3DDataValue());
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();
        saveOrigin(tag);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
