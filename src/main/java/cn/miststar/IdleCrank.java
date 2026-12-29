package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 木石陈列机只记摇把的短暂动作，不注册库存、能力或逐刻回调，也不保存转动状态。
final class IdleCrank extends BlockEntity {
    private static final int TURN=1;
    private static final List<DeferredHolder<Block,Housing>> BLOCKS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<IdleCrank>> TYPE=TYPES.register("idle_crank",()->
            BlockEntityType.Builder.of(IdleCrank::new,BLOCKS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    static DeferredHolder<Block,Housing> register(String id,int tier) {
        var block=Miststar.BLOCKS.register(id,()->new Housing(id,tier));
        BLOCKS.add(block);
        return block;
    }

    static void register(IEventBus bus) { TYPES.register(bus); }

    final String id;
    private long until=Long.MIN_VALUE;

    private IdleCrank(BlockPos pos,BlockState state) {
        super(TYPE.get(),pos,state);
        id=((Housing)state.getBlock()).id;
    }

    boolean turning() { return level!=null && !isRemoved() && level.getGameTime()<until; }

    // 按住右键通常每四刻续一次，另留三刻缓冲。快速连点不会累积松手后的转动时间。
    private void turn() { until=level.getGameTime()+7; }

    static final class Housing extends Machines.Housing implements EntityBlock {
        private final String id;

        private Housing(String id,int tier) {
            super(tier);
            this.id=id;
        }

        @Override public IdleCrank newBlockEntity(BlockPos pos,BlockState state) { return new IdleCrank(pos,state); }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (hit.getDirection()==Direction.UP && player instanceof ServerPlayer sp && sp.getMainHandItem().isEmpty()
                    && level.getBlockEntity(pos) instanceof IdleCrank crank && GridPowerCrank.canTurn(crank,sp)) {
                crank.turn();
                level.blockEvent(pos,this,TURN,0);
            }
            return super.useWithoutItem(state,level,pos,player,hit);
        }

        @Override protected boolean triggerEvent(BlockState state,Level level,BlockPos pos,int event,int data) {
            if (event!=TURN || !(level.getBlockEntity(pos) instanceof IdleCrank crank)) return false;
            if (level.isClientSide) crank.turn();
            return true;
        }
    }
}
