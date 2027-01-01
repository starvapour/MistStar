package cn.miststar;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

// 外壳只存朝向和分格编号，客户端碰撞、选取与反查原构件都不依赖远处主控是否加载
final class ColliderShell extends Block {
    private static final List<ColliderShape.Cell> RING=extensions(false),TRAP=extensions(true);
    private static final IntegerProperty CELL=IntegerProperty.create("cell",0,15);
    private static final IntegerProperty BAND=IntegerProperty.create("band",0,(RING.size()+TRAP.size()-1)>>4);
    private static final DeferredHolder<Block,ColliderShell> SHELL=Miststar.BLOCKS.register("collider_shell",ColliderShell::new);
    private static final int UPDATE=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final ThreadLocal<Boolean> CLEARING=new ThreadLocal<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,ColliderShell::checkBreak);
        NeoForge.EVENT_BUS.addListener(ColliderCleanup::loaded);
    }

    private ColliderShell() {
        super(Properties.of().strength(4,8).sound(SoundType.METAL).noOcclusion().dynamicShape()
                .noLootTable().pushReaction(PushReaction.BLOCK));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(Research.FACING,BAND,CELL);
    }

    private static List<ColliderShape.Cell> extensions(boolean tank) {
        return ColliderShape.cells(tank).stream().filter(c->!c.real()).toList();
    }

    // 保留原方环编号，磁阱的延伸段接在其后
    private static BlockState shell(Direction front,boolean tank,int index) {
        if (tank) index+=RING.size();
        return SHELL.get().defaultBlockState().setValue(Research.FACING,front).setValue(BAND,index>>4).setValue(CELL,index&15);
    }

    private static ColliderShape.Cell cell(BlockState state) {
        int index=state.getValue(BAND)*16+state.getValue(CELL);
        if (index<RING.size()) return RING.get(index);
        index-=RING.size();
        return index<TRAP.size()?TRAP.get(index):null;
    }

    private static BlockPos offset(Direction front,ColliderShape.Cell cell) {
        return ResearchPlan.relative(BlockPos.ZERO,front,cell.x()-ResearchPlan.half(cell.tank()),cell.y(),cell.z());
    }

    private static BlockPos origin(BlockPos hit,BlockState state) {
        return hit.subtract(offset(state.getValue(Research.FACING),cell(state)));
    }

    // 原构件不改 ID、接口或方块实体，未附接的散件沿用各自原有形状
    static VoxelShape shape(BlockGetter world,BlockPos pos,BlockState state) {
        if (!state.getValue(Research.FORMED)) return null;
        BlockPos root;
        boolean tank=state.is(Research.get(Research.TRAP));
        if (tank || state.is(Research.get(Research.COLLIDER))) root=pos;
        else if (world.getBlockEntity(pos) instanceof ResearchNode node && node.origin()!=null) {
            root=node.origin();
            tank=node.tank();
        } else return null;
        var front=state.getValue(Research.FACING);
        var right=front.getClockWise();
        int dx=pos.getX()-root.getX(),dz=pos.getZ()-root.getZ();
        var cell=ColliderShape.of(tank).cell(ResearchPlan.half(tank)+right.getStepX()*dx+right.getStepZ()*dz,
                pos.getY()-root.getY(),-front.getStepX()*dx-front.getStepZ()*dz);
        return cell!=null && cell.real()?cell.shape(front):null;
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        var cell=cell(state);
        return cell==null?Shapes.empty():cell.shape(state.getValue(Research.FACING));
    }

    // 一次验完再落块，重载允许已经属于这一台的同位外壳，不能借此覆盖别的机器或管道
    static BlockPos assemble(ResearchCore core) {
        if (core.online() || !(core.getLevel() instanceof ServerLevel level)) return null;
        var root=core.getBlockPos();
        var front=core.facing();
        boolean tank=core.tank();
        var cells=tank?TRAP:RING;
        for (int i=0;i<cells.size();i++) {
            var pos=root.offset(offset(front,cells.get(i)));
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return pos;
            var state=level.getBlockState(pos);
            if (!state.isAir() && state!=shell(front,tank,i)) return pos;
        }
        for (int i=0;i<cells.size();i++) {
            var pos=root.offset(offset(front,cells.get(i)));
            var state=level.getBlockState(pos);
            var expected=shell(front,tank,i);
            if (state==expected) continue;
            if (!state.isAir() || !level.setBlock(pos,expected,UPDATE)) {
                removed(level,root,front,tank);
                return pos;
            }
        }
        ColliderCleanup.get(level).cancel(root,front,tank?Research.TRAP:Research.COLLIDER);
        return null;
    }

    static void clear(ResearchCore core) {
        if (core.formed()) removed(core.getLevel(),core.getBlockPos(),core.facing(),core.tank());
    }

    static void removed(Level level,BlockPos root,Direction front,boolean tank) {
        if (level instanceof ServerLevel world) clear(world,root,front,tank,null);
    }

    static void clear(ServerLevel level,BlockPos root,Direction front,boolean tank,ChunkPos only) {
        var cells=tank?TRAP:RING;
        var deferred=new HashSet<Long>();
        CLEARING.set(true);
        try {
            for (int i=0;i<cells.size();i++) {
                var pos=root.offset(offset(front,cells.get(i)));
                if (only!=null && ChunkPos.asLong(pos)!=only.toLong()) continue;
                if (!VaporCloud.loaded(level,pos)) {
                    long chunk=ChunkPos.asLong(pos);
                    if (deferred.add(chunk)) ColliderCleanup.get(level).defer(chunk,root,front,tank?Research.TRAP:Research.COLLIDER);
                } else if (level.getBlockState(pos)==shell(front,tank,i)) {
                    level.setBlock(pos,Blocks.AIR.defaultBlockState(),UPDATE);
                }
            }
        } finally {
            CLEARING.remove();
        }
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        super.onRemove(state,level,pos,next,moving);
        if (level.isClientSide || CLEARING.get()!=null || state==next || cell(state)==null) return;
        var core=owner(level,pos,state);
        if (core!=null) core.breakPart(null);
        else {
            var root=origin(pos,state);
            var front=state.getValue(Research.FACING);
            if (cell(state).tank() && level instanceof ServerLevel world)
                ColliderCleanup.get(world).ruptureDetached(world,root,front,pos);
            removed(level,root,front,cell(state).tank());
        }
    }

    static ResearchCore owner(Level level,BlockPos hit) {
        return VaporCloud.loaded(level,hit)?owner(level,hit,level.getBlockState(hit)):null;
    }

    private static ResearchCore owner(Level level,BlockPos hit,BlockState state) {
        if (!(state.getBlock() instanceof ColliderShell) || cell(state)==null) return null;
        var root=origin(hit,state);
        return VaporCloud.loaded(level,root) && level.getBlockEntity(root) instanceof ResearchCore core
                && !core.isRemoved() && core.formed() && core.tank()==cell(state).tank()
                && core.facing()==state.getValue(Research.FACING)?core:null;
    }

    private static ResearchPlan.Part component(BlockState state) {
        var cell=cell(state);
        return cell==null || cell.index()<=0?null:ResearchPlan.layout(cell.tank()).get(cell.index());
    }

    private static BlockState original(BlockState state) {
        return ResearchPlan.state(component(state),state.getValue(Research.FACING)).setValue(Research.FORMED,true);
    }

    static BlockPos part(Level level,BlockPos hit) {
        if (!VaporCloud.loaded(level,hit)) return null;
        var state=level.getBlockState(hit);
        if (!(state.getBlock() instanceof ColliderShell) || component(state)==null) return null;
        return ResearchPlan.pos(origin(hit,state),state.getValue(Research.FACING),cell(state).tank(),component(state));
    }

    @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
        var part=component(state);
        return part==null?ItemStack.EMPTY:new ItemStack(Research.get(part.id()));
    }

    @Override protected float getDestroyProgress(BlockState state,Player player,BlockGetter level,BlockPos pos) {
        return component(state)==null?0:original(state).getDestroyProgress(player,level,pos);
    }

    @Override public boolean canHarvestBlock(BlockState state,BlockGetter level,BlockPos pos,Player player) {
        return component(state)!=null && original(state).canHarvestBlock(level,pos,player);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                         Player player,InteractionHand hand,BlockHitResult hit) {
        return player.isShiftKeyDown()?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            var core=owner(level,pos);
            if (core==null || !sp.isAlive() || sp.isSpectator() || !sp.mayBuild() || !sp.canInteractWithBlock(pos,0)
                    || !level.mayInteract(sp,pos) || !level.mayInteract(sp,core.getBlockPos())) return InteractionResult.FAIL;
            core.open(sp,pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static BlockPos target(Level level,BlockPos hit,BlockState state,ServerPlayer player) {
        var pos=part(level,hit);
        if (pos==null || level.getBlockState(hit)!=state || !VaporCloud.loaded(level,pos)
                || !player.isAlive() || player.isSpectator() || !player.canInteractWithBlock(hit,0)
                || !level.mayInteract(player,hit) || !level.mayInteract(player,pos)) return null;
        var root=origin(hit,state);
        return level.mayInteract(player,root) && level.getBlockState(pos)==original(state)
                && level.getBlockEntity(pos) instanceof ResearchNode node && node.tank()==cell(state).tank() && node.belongs(root)?pos:null;
    }

    // 原版对命中位置先判权限，再把原件的位置交给领地等保护模组，拒绝时还未扣工具耐久
    private static void checkBreak(BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof ColliderShell) || !(event.getPlayer() instanceof ServerPlayer sp)) return;
        var level=sp.serverLevel();
        var pos=target(level,event.getPos(),event.getState(),sp);
        if (pos==null || CommonHooks.fireBlockBreak(level,sp.gameMode.getGameModeForPlayer(),sp,pos,
                level.getBlockState(pos)).isCanceled() || !pos.equals(target(level,event.getPos(),event.getState(),sp)))
            event.setCanceled(true);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                  boolean harvest,FluidState fluid) {
        if (level.isClientSide) return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
        if (!(player instanceof ServerPlayer sp)) return false;
        var real=target(level,pos,state,sp);
        return real!=null && level.getBlockState(real).onDestroyedByPlayer(level,real,sp,harvest,level.getFluidState(real));
    }

    // 原件 onRemove 负责整机解体，原版仅在生存且成功采下时调用一次，避免二次挖掘、扣耐久或复制战利品
    @Override public void playerDestroy(Level level,Player player,BlockPos pos,BlockState state,BlockEntity entity,ItemStack tool) {
        var part=component(state);
        if (part==null) return;
        // 外壳不映射主控，装料罐的主控已湮灭，或留有等待回载的清理记录
        var root=origin(pos,state);
        var face=state.getValue(Research.FACING);
        if (cell(state).tank() && level instanceof ServerLevel world && (VaporCloud.loaded(level,root)
                ? !level.getBlockState(root).is(Research.get(Research.TRAP))
                : ColliderCleanup.get(world).pendingRupture(root,root,face))) return;
        var real=original(state);
        real.getBlock().playerDestroy(level,player,ResearchPlan.pos(root,face,cell(state).tank(),part),real,null,tool);
    }
}
