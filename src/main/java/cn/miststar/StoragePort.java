package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;

final class StoragePort extends BlockEntity {
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StoragePort>> TYPE=Storage.TYPES.register("storage_port",()->
            BlockEntityType.Builder.of(StoragePort::new,Storage.PORTS.stream().map(s->s.get()).toArray(Block[]::new)).build(null));

    static void register(net.neoforged.bus.api.IEventBus bus) { StorageTransfer.register(bus); }

    final int tier;
    boolean active;
    StorageCore owner;

    StoragePort(BlockPos pos,BlockState state) {
        super(TYPE.get(),pos,state);
        tier=((Storage.Unit)state.getBlock()).tier;
    }

    int mode() { return getBlockState().getValue(Storage.MODE); }
    Direction outward() { return getBlockState().getValue(Storage.NORMAL); }

    StorageCore core() {
        return owner!=null && !isRemoved() && owner.operational() && getBlockState().getValue(Storage.FORMED)?owner:null;
    }

    boolean cycle(boolean reverse) {
        int next=(mode()+(reverse?3:1))%4;
        return select(next);
    }

    boolean select(int next) {
        boolean automatic=tier>=3 && (next==1 || next==2) && (mode()==0 || mode()==3 || active);
        if (tier==2 && next==2 && owner!=null && owner.kind==Storage.Kind.POWER) automatic=true;
        return configure(next,automatic);
    }

    boolean configure(int mode,boolean automatic) {
        var matrix=core();
        if (matrix==null || level.isClientSide || mode<0 || mode>3 || matrix.transfer.busy()) return false;
        if (automatic && (mode==0 || mode==3 || tier<3 && !(mode==2 && matrix.kind==Storage.Kind.POWER))) return false;
        if (mode==mode() && automatic==active) return true;
        active=automatic;
        var before=getBlockState();
        var after=before.setValue(Storage.MODE,mode);
        if (after!=before) level.setBlock(worldPosition,after,Block.UPDATE_CLIENTS);
        setChanged();
        refresh();
        return true;
    }

    void refresh() {
        invalidateCapabilities();
        var state=getBlockState();
        level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        var external=worldPosition.relative(outward());
        MachinePortState.dirty(level,external);
        if (VaporCloud.loaded(level,external)) level.neighborChanged(external,state.getBlock(),worldPosition);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putBoolean("Active",active);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        active=tag.getBoolean("Active");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
