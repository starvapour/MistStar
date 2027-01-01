package cn.miststar;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import static cn.miststar.Machines.FACING;

// 分格编号和朝向可反推唯一主控，不在每个延伸格建立方块实体
final class RocketShell extends Rocket.Part {
    private static final IntegerProperty CELL=IntegerProperty.create("cell",0,15);
    private static final IntegerProperty BAND=IntegerProperty.create("band",0,(RocketShape.CELLS.size()-1)>>4);
    private static final DeferredHolder<Block,RocketShell> SHELL=Miststar.BLOCKS.register("rocket_machine_shell",RocketShell::new);
    private static final int UPDATE=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final ThreadLocal<Boolean> CLEARING=new ThreadLocal<>();

    static void register() { NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,RocketShell::checkBreak); }

    private RocketShell() {
        super(Properties.of().strength(4,8).sound(SoundType.METAL).noOcclusion().dynamicShape()
                .noLootTable().pushReaction(PushReaction.BLOCK));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,BAND,CELL);
    }

    private static BlockState shell(Direction front,RocketShape.Cell cell) {
        return SHELL.get().defaultBlockState().setValue(FACING,front)
                .setValue(BAND,cell.index()>>4).setValue(CELL,cell.index()&15);
    }

    private static RocketShape.Cell cell(BlockState state) {
        if (!(state.getBlock() instanceof RocketShell)) return null;
        int index=state.getValue(BAND)*16+state.getValue(CELL);
        return index<RocketShape.CELLS.size()?RocketShape.CELLS.get(index):null;
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        var cell=cell(state);
        return cell==null?Shapes.empty():cell.shape(state.getValue(FACING));
    }

    static boolean belongs(BlockState state,BlockPos pos,BlockPos origin,Direction front,String id) {
        var cell=cell(state);
        return cell!=null && state.getValue(FACING)==front && cell.id().equals(id)
                && cell.root(pos,front).below().equals(origin);
    }

    static BlockPos obstruction(Level level,BlockPos origin,Direction front,String id) {
        var root=origin.above();
        for (var cell:RocketShape.cells(id)) {
            var pos=cell.at(root,front);
            if (!VaporCloud.loaded(level,pos)) return pos;
            var state=level.getBlockState(pos);
            if (!state.isAir() && state!=shell(front,cell)) return pos;
        }
        return null;
    }

    static BlockPos install(RocketCore core) {
        if (!(core.getLevel() instanceof ServerLevel level)) return null;
        var root=core.getBlockPos();
        var front=core.facing();
        for (var cell:RocketShape.cells(core.id())) {
            var pos=cell.at(root,front);
            var expected=shell(front,cell);
            var state=level.getBlockState(pos);
            if (cell.support() && core.stages()==0) {
                if (state==expected) remove(level,pos);
            } else if (state!=expected && (!state.isAir() || !level.setBlock(pos,expected,UPDATE))) return pos;
        }
        ColliderCleanup.get(level).cancel(root,front,core.id());
        return null;
    }

    private static void remove(ServerLevel level,BlockPos pos) {
        CLEARING.set(true);
        try {
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),UPDATE);
        } finally {
            CLEARING.remove();
        }
    }

    static void clear(ServerLevel level,BlockPos root,Direction front,String kind,ChunkPos only) {
        var deferred=new HashSet<Long>();
        for (var cell:RocketShape.cells(kind)) {
            var pos=cell.at(root,front);
            if (only!=null && ChunkPos.asLong(pos)!=only.toLong()) continue;
            if (!VaporCloud.loaded(level,pos)) {
                long chunk=ChunkPos.asLong(pos);
                if (deferred.add(chunk)) ColliderCleanup.get(level).defer(chunk,root,front,kind);
            } else if (level.getBlockState(pos)==shell(front,cell)) remove(level,pos);
        }
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        super.onRemove(state,level,pos,next,moving);
        if (!(level instanceof ServerLevel server) || CLEARING.get()!=null || state==next) return;
        var cell=cell(state);
        if (cell==null) return;
        var front=state.getValue(FACING);
        var root=cell.root(pos,front);
        var core=RocketPorts.controller(level,root);
        if (core!=null && core.getBlockPos().equals(root) && core.id().equals(cell.id()) && core.facing()==front)
            core.disconnected(pos);
        else clear(server,root,front,cell.id(),null);
    }

    static RocketCore owner(Level level,BlockPos pos) {
        if (!VaporCloud.loaded(level,pos)) return null;
        var state=level.getBlockState(pos);
        var cell=cell(state);
        if (cell==null) return null;
        var front=state.getValue(FACING);
        var root=cell.root(pos,front);
        var core=RocketPorts.controller(level,root);
        return core!=null && core.getBlockPos().equals(root) && core.id().equals(cell.id()) && core.facing()==front?core:null;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        return player.isShiftKeyDown()?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private static BlockState original(RocketShape.Cell cell) {
        return Rocket.block(cell.part().id()).defaultBlockState();
    }

    @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
        var cell=cell(state);
        return cell==null?ItemStack.EMPTY:new ItemStack(Rocket.get(cell.part().id()));
    }

    @Override protected float getDestroyProgress(BlockState state,Player player,BlockGetter level,BlockPos pos) {
        var cell=cell(state);
        return cell==null?0:original(cell).getDestroyProgress(player,level,pos);
    }

    @Override public boolean canHarvestBlock(BlockState state,BlockGetter level,BlockPos pos,Player player) {
        var cell=cell(state);
        return cell!=null && original(cell).canHarvestBlock(level,pos,player);
    }

    private static BlockPos target(ServerPlayer player,BlockPos hit,BlockState state) {
        var level=player.serverLevel();
        var core=owner(level,hit);
        if (core==null || level.getBlockState(hit)!=state || !RocketMenu.reachable(player,core,hit)) return null;
        var cell=cell(state);
        var pos=cell.original(hit,core.facing());
        return VaporCloud.loaded(level,pos) && level.mayInteract(player,pos) && level.getBlockState(pos)==original(cell)
                && RocketPorts.controller(level,pos)==core?pos:null;
    }

    // 在工具扣耐久前也向真实构件发出采掘检查，保护范围内的原件不能通过延伸段拆走
    private static void checkBreak(BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof RocketShell) || !(event.getPlayer() instanceof ServerPlayer player)) return;
        var level=player.serverLevel();
        var pos=target(player,event.getPos(),event.getState());
        if (pos==null || CommonHooks.fireBlockBreak(level,player.gameMode.getGameModeForPlayer(),player,pos,
                level.getBlockState(pos)).isCanceled() || !pos.equals(target(player,event.getPos(),event.getState())))
            event.setCanceled(true);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                 boolean harvest,FluidState fluid) {
        if (level.isClientSide) return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
        if (!(player instanceof ServerPlayer p)) return false;
        var real=target(p,pos,state);
        return real!=null && level.getBlockState(real).onDestroyedByPlayer(level,real,p,harvest,level.getFluidState(real));
    }

    @Override public void playerDestroy(Level level,Player player,BlockPos pos,BlockState state,BlockEntity entity,ItemStack tool) {
        var cell=cell(state);
        if (cell==null) return;
        var real=original(cell);
        real.getBlock().playerDestroy(level,player,cell.original(pos,state.getValue(FACING)),real,null,tool);
    }
}
