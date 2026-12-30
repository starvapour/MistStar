package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

// 光照线程只查区块光源表，不跨线程访问机器、液仓或相邻区块
abstract class MachineLight extends BlockEntity {
    private int published=-1;

    MachineLight(BlockEntityType<?> type,BlockPos pos,BlockState state) {
        super(type,pos,state);
    }

    // 成型时原单机配置单独落盘，机组配置由专件持久化。
    int[] standaloneSides;
    int redstoneMode;

    MachineLight signalOwner() { return this; }

    boolean signalPort() {
        return MachineRedstone.supports(this) && (this instanceof MachineEntity || this instanceof GridPowerEntity)
                && Factories.workingPlan(this)!=null;
    }

    boolean redstoneAllowed() {
        if (redstoneMode==0) return true;
        if (this instanceof MachineEntity machine) return redstoneAllowed(Factories.inspect(machine),machine.sides);
        if (this instanceof GridPowerEntity grid) return redstoneAllowed(Factories.inspect(grid),grid.sides);
        return level.hasNeighborSignal(worldPosition)==(redstoneMode==1);
    }

    final boolean redstoneAllowed(Factories.Line line,int[] sides) {
        if (redstoneMode==0) return true;
        boolean powered=line.id().isEmpty()?level.hasNeighborSignal(worldPosition):MachineRedstone.powered(this,sides);
        return powered==(redstoneMode==1);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        if (redstoneMode!=0) tag.putByte("RedstoneMode",(byte)redstoneMode);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        int mode=tag.getByte("RedstoneMode");
        redstoneMode=mode>=1 && mode<=2 && MachineRedstone.supports(this)?mode:0;
    }

    static int idle(int tier) { return tier==5?8:0; }

    static int working(String kind,int tier) {
        if (tier>=6) return 0;
        return switch (kind) {
            case "kiln","melter" -> 13;
            case "alloy" -> 12;
            case "caster","generator","geothermal_generator","biomass_generator" -> 11;
            default -> tier<2?0:tier==5?10:4+tier;
        };
    }

    static int fluid(FluidStack stack) {
        return stack.isEmpty()?0:stack.getFluidType().getLightLevel(stack);
    }

    static int read(BlockState state,BlockGetter world,BlockPos pos) {
        var lights=world.getAuxLightManager(pos);
        return lights==null?state.getLightEmission():Math.max(state.getLightEmission(),lights.getLightAt(pos));
    }

    abstract int emission();

    // 能脉底光由方块静态给出，只有更亮的工作灯或内容物才写入区块
    private boolean publish(int value) {
        int next=value>getBlockState().getLightEmission()?value:0;
        if (published==next || level==null || isRemoved()) return false;
        var lights=level.getAuxLightManager(worldPosition);
        if (lights==null) return false;
        published=next;
        if (lights.getLightAt(worldPosition)==next) return false;
        lights.setLightAt(worldPosition,next);
        return true;
    }

    final void updateLight(boolean changed) {
        if (level==null || level.isClientSide || isRemoved()) return;
        if (publish(emission()) || changed) {
            var state=getBlockState();
            level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        }
    }

    // 整区块随 NeoForge 保存和发送光源，局部更新随原有机器包携带亮度，不传整仓数据
    final CompoundTag withLight(CompoundTag tag) {
        tag.putByte("MachineLight",(byte)emission());
        return tag;
    }

    @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup) {
        super.onDataPacket(connection,packet,lookup);
        publish(packet.getTag().getByte("MachineLight"));
    }

    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider lookup) {
        super.handleUpdateTag(tag,lookup);
        publish(tag.getByte("MachineLight"));
    }

    // 区块卸载时保留光源表，单块移除或替换由 NeoForge 清灯，重载后重新核对有效亮度
    @Override public void onLoad() {
        super.onLoad();
        published=-1;
        updateLight(false);
    }
}
