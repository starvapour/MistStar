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
    private boolean pull,push=true;
    StorageCore owner;

    StoragePort(BlockPos pos,BlockState state) {
        super(TYPE.get(),pos,state);
        tier=((Storage.Unit)state.getBlock()).tier;
        active=automatic(mode());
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

    private boolean automatic(int mode) {
        if (tier<2 || tier>5) return false;
        if (mode==1) return tier>=3 && pull;
        // 羽毛直接生成的铁制输出口在组装时核对仓型
        return mode==2 && push && (tier>=3 || owner==null || owner.kind==Storage.Kind.POWER);
    }

    boolean select(int next) { return configure(next,automatic(next)); }

    private void setActive(int mode,boolean automatic) {
        active=automatic;
        if (mode==1) pull=automatic;
        if (mode==2) push=automatic;
    }

    boolean configure(int mode,boolean automatic) {
        var matrix=core();
        if (matrix==null || level.isClientSide || mode<0 || mode>3 || matrix.transfer.busy()) return false;
        if (automatic && (mode==0 || mode==3 || tier<3 && !(mode==2 && matrix.kind==Storage.Kind.POWER))) return false;
        if (mode==mode() && automatic==active) return true;
        setActive(mode,automatic);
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
        if (pull) tag.putBoolean("Pull",true);
        if (!push) tag.putBoolean("Push",false);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        pull=MachinePortState.automatic(tag,"Pull");
        push=MachinePortState.automatic(tag,"Push");
        // 旧端口的 Active 只表示当前方向，切换方向时不沿用
        if (tag.contains("Active")) setActive(mode(),tag.getBoolean("Active"));
        else active=automatic(mode());
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
