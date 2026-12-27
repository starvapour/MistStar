package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

class SlidingGlass extends Block implements EntityBlock {
    static final BooleanProperty OPEN=BlockStateProperties.OPEN, POWERED=BlockStateProperties.POWERED;
    static final BooleanProperty RIGHT=BooleanProperty.create("right"), PARKED=BooleanProperty.create("parked"), OFFSET=BooleanProperty.create("offset");
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final EnumProperty<DoubleBlockHalf> DOOR=BlockStateProperties.DOUBLE_BLOCK_HALF;
    static final EnumProperty<Half> HATCH=BlockStateProperties.HALF;
    static final DeferredHolder<Block, SlidingGlass> GLASS=panel("sliding_glass_door",false,false);
    static final DeferredHolder<Block, SlidingGlass> GLASS_HATCH=panel("sliding_glass_trapdoor",true,false);
    static final DeferredHolder<Block, SlidingGlass> CRYSTAL=panel("flowing_crystal_door",false,true);
    static final DeferredHolder<Block, SlidingGlass> CRYSTAL_HATCH=panel("flowing_crystal_trapdoor",true,true);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Track>> TYPE=Miststar.ANCHORS.register("sliding_glass",
            ()->BlockEntityType.Builder.of(Track::new,GLASS.get(),GLASS_HATCH.get(),CRYSTAL.get(),CRYSTAL_HATCH.get()).build(null));
    private static final int SYNC=UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE;

    private static DeferredHolder<Block, SlidingGlass> panel(String id,boolean hatch,boolean crystal) {
        var block=Miststar.BLOCKS.register(id,()->hatch?new Hatch(crystal):new SlidingGlass(crystal));
        Miststar.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));
        return block;
    }
    static void register() {}

    // 用子类区分同名的上下半扇和上下贴面属性，方块状态在基类构造期间创建
    private static final class Hatch extends SlidingGlass {
        Hatch(boolean crystal) { super(crystal); }
    }
    private SlidingGlass(boolean crystal) {
        super(Properties.of().sound(crystal?SoundType.AMETHYST:SoundType.GLASS).noOcclusion().pushReaction(PushReaction.BLOCK)
                .strength(crystal?4:1.5f,crystal?Blocks.OBSIDIAN.getExplosionResistance():6)
                .lightLevel(s->crystal && occupied(s)?12:0));
        var state=defaultBlockState().setValue(FACING,Direction.NORTH).setValue(RIGHT,true)
                .setValue(OPEN,false).setValue(POWERED,false).setValue(OFFSET,false).setValue(PARKED,false);
        registerDefaultState(this instanceof Hatch?state.setValue(HATCH,Half.BOTTOM):state.setValue(DOOR,DoubleBlockHalf.LOWER));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(FACING,RIGHT,OPEN,POWERED,PARKED,OFFSET);
        if (this instanceof Hatch) b.add(HATCH);
        else b.add(DOOR);
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACING,r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) {
        return m==Mirror.NONE?s:rotate(s,m.getRotation(s.getValue(FACING))).cycle(RIGHT);
    }

    // 轨道留在原位，只有真实面板所在格有碰撞和流晶光照
    static boolean occupied(BlockState s) { return s.getValue(OPEN)==s.getValue(PARKED); }
    static Direction slide(BlockState s) {
        var facing=s.getValue(FACING);
        return s.getValue(RIGHT)?facing.getClockWise():facing.getCounterClockWise();
    }
    static Direction normal(BlockState s) {
        if (s.hasProperty(DOOR)) return s.getValue(FACING).getOpposite();
        return s.getValue(HATCH)==Half.TOP?Direction.UP:Direction.DOWN;
    }
    static BlockPos slot(BlockPos p,BlockState s) {
        return p.relative(slide(s)).relative(normal(s),s.getValue(OFFSET)?1:0);
    }
    private static BlockPos origin(BlockPos p,BlockState s) {
        if (s.getValue(PARKED)) p=p.relative(slide(s),-1).relative(normal(s),s.getValue(OFFSET)?-1:0);
        return s.hasProperty(DOOR) && s.getValue(DOOR)==DoubleBlockHalf.UPPER?p.below():p;
    }
    private static BlockState root(BlockState s) {
        s=s.setValue(PARKED,false);
        return s.hasProperty(DOOR)?s.setValue(DOOR,DoubleBlockHalf.LOWER):s;
    }
    private static VoxelShape slab(Direction d,int thickness) {
        return switch (d) {
            case NORTH -> box(0,0,0,16,16,thickness);
            case SOUTH -> box(0,0,16-thickness,16,16,16);
            case EAST -> box(16-thickness,0,0,16,16,16);
            case WEST -> box(0,0,0,thickness,16,16);
            case UP -> box(0,16-thickness,0,16,16,16);
            case DOWN -> box(0,0,0,16,thickness,16);
        };
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        var out=normal(s);
        if (s.getValue(PARKED) && s.getValue(OFFSET)) out=out.getOpposite();
        var panel=slab(out,3);
        return occupied(s)?panel:Shapes.join(panel,slab(slide(s),1),BooleanOp.AND);
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return occupied(s)?getShape(s,w,p,c):Shapes.empty();
    }
    @Override protected boolean isPathfindable(BlockState s,PathComputationType type) {
        return type!=PathComputationType.WATER && !occupied(s);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        if (s.hasProperty(HATCH) || s.getValue(PARKED)) return true;
        if (s.getValue(DOOR)==DoubleBlockHalf.UPPER) return w.getBlockState(p.below())==root(s);
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    private static boolean allowed(Level w,BlockPos p,Player player) {
        return !w.isOutsideBuildHeight(p) && w.hasChunkAt(p) && w.getWorldBorder().isWithinBounds(p)
                && (player==null || w.mayInteract(player,p));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var w=context.getLevel();
        var p=context.getClickedPos();
        var player=context.getPlayer();
        if (!allowed(w,p,player) || !w.getFluidState(p).isEmpty()) return null;
        var facing=context.getHorizontalDirection();
        var click=context.getClickLocation().subtract(p.getCenter());
        var right=click.dot(Vec3.atLowerCornerOf(facing.getClockWise().getNormal()))>=0;
        var s=defaultBlockState().setValue(FACING,facing).setValue(RIGHT,right);
        if (s.hasProperty(HATCH)) {
            var face=context.getClickedFace();
            return s.setValue(HATCH,face==Direction.DOWN || face!=Direction.UP && click.y>0?Half.TOP:Half.BOTTOM);
        }
        if (!allowed(w,p.above(),player) || !w.isEmptyBlock(p.above())
                || !w.isUnobstructed(s,p.above(),CollisionContext.empty())) return null;
        return s;
    }
    private static boolean sameTrack(BlockState s,BlockState other) {
        return other.is(s.getBlock()) && !other.getValue(PARKED) && other.getValue(DOOR)==DoubleBlockHalf.LOWER
                && other.getValue(FACING)==s.getValue(FACING);
    }

    private static BlockState pairDoor(Level w,BlockPos p,BlockState s,Player player) {
        // 两扇沿相反方向滑出，把手便在接缝处相向，优先保留落点选定的滑向
        var placed=s;
        for (int i=0;i<2;i++,placed=placed.cycle(RIGHT)) {
            var toward=slide(placed).getOpposite();
            var q=p.relative(toward);
            if (!allowed(w,q,player) || !allowed(w,q.above(),player)) continue;
            var other=w.getBlockState(q);
            if (!sameTrack(s,other) || w.getBlockState(q.above())!=other.setValue(DOOR,DoubleBlockHalf.UPPER)) continue;
            if (slide(other)==toward) return placed;
            // 不反转正在使用的轨道，也不拆散相邻的另一对门
            var far=q.relative(toward);
            if (other.getValue(OPEN) || !w.hasChunkAt(far)) continue;
            var partner=w.getBlockState(far);
            if (sameTrack(s,partner) && slide(partner)==toward) continue;
            write(w,q,other.cycle(RIGHT));
            return placed;
        }
        return s;
    }

    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack) {
        var player=entity instanceof Player owner?owner:null;
        if (s.hasProperty(DOOR)) {
            if (!w.isClientSide) {
                var paired=pairDoor(w,p,s,player);
                if (paired!=s) w.setBlock(p,paired,SYNC);
                s=paired;
            }
            w.setBlock(p.above(),s.setValue(DOOR,DoubleBlockHalf.UPPER),UPDATE_ALL);
        }
        if (!w.isClientSide && powered(w,p,s)) move(w,p,s,true,true,player);
    }

    private static boolean powered(Level w,BlockPos p,BlockState s) {
        return w.hasNeighborSignal(p) || s.hasProperty(DOOR) && w.hasNeighborSignal(p.above());
    }
    private static boolean clear(Level w,BlockPos p,BlockState s,Player player) {
        return allowed(w,p,player) && w.isEmptyBlock(p) && w.isUnobstructed(s,p,CollisionContext.empty());
    }
    private static boolean fits(Level w,BlockPos p,BlockState s,Player player) {
        var parked=s.setValue(PARKED,true);
        for (int y=0;y<(s.hasProperty(DOOR)?2:1);y++) {
            var base=p.above(y);
            if (!clear(w,slot(base,s),parked,player)) return false;
            if (s.getValue(OFFSET)) {
                var wall=base.relative(slide(s));
                if (!allowed(w,wall,null)) return false;
                var support=w.getBlockState(wall);
                if (support.getBlock() instanceof SlidingGlass || !support.isFaceSturdy(w,wall,normal(s))
                        || !clear(w,base.relative(normal(s)),parked,player)) return false;
            }
        }
        return true;
    }
    private static BlockState chooseSlot(Level w,BlockPos p,BlockState s,Player player) {
        // 先试同平面，再试贴墙收纳，另一侧仅在首选侧受阻时使用
        for (int i=0;i<2;i++,s=s.cycle(RIGHT)) {
            var flush=s.setValue(OFFSET,false);
            if (fits(w,p,flush,player)) return flush;
            var raised=s.setValue(OFFSET,true);
            if (fits(w,p,raised,player)) return raised;
        }
        return null;
    }
    private static void write(Level w,BlockPos p,BlockState s) {
        w.setBlock(p,s,SYNC);
        if (s.hasProperty(DOOR)) w.setBlock(p.above(),s.setValue(DOOR,DoubleBlockHalf.UPPER),SYNC);
    }
    private static void erase(Level w,BlockPos p,BlockState expected) {
        if (w.getBlockState(p)==expected) w.removeBlock(p,false);
    }
    private static void clearSlot(Level w,BlockPos p,BlockState s) {
        var parked=s.setValue(PARKED,true);
        erase(w,slot(p,s),parked);
        if (s.hasProperty(DOOR)) erase(w,slot(p,s).above(),parked.setValue(DOOR,DoubleBlockHalf.UPPER));
    }
    private static boolean move(Level w,BlockPos p,BlockState s,boolean open,boolean power,Player player) {
        boolean door=s.hasProperty(DOOR);
        if (!allowed(w,p,player) || w.getBlockState(p)!=s || door && (!allowed(w,p.above(),player)
                || w.getBlockState(p.above())!=s.setValue(DOOR,DoubleBlockHalf.UPPER))) return false;
        var next=s.setValue(OPEN,open).setValue(POWERED,power);
        if (s.getValue(OPEN)) {
            var target=slot(p,s);
            var parked=s.setValue(PARKED,true);
            if (!allowed(w,target,player) || w.getBlockState(target)!=parked || door && (!allowed(w,target.above(),player)
                    || w.getBlockState(target.above())!=parked.setValue(DOOR,DoubleBlockHalf.UPPER))) return false;
            if (!open && (!w.isUnobstructed(next,p,CollisionContext.empty())
                    || door && !w.isUnobstructed(next,p.above(),CollisionContext.empty()))) {
                // 踩过压力板时玩家可能还在门框里，离开后再断电合拢
                if (player==null && !power && s.getValue(POWERED)) w.scheduleTick(p,s.getBlock(),5);
                return false;
            }
        } else if (open) {
            next=chooseSlot(w,p,next,player);
            if (next==null) return false;
        }
        write(w,p,next);
        if (open) write(w,slot(p,next),next.setValue(PARKED,true));
        else if (s.getValue(OPEN)) clearSlot(w,p,s);
        if (open!=s.getValue(OPEN)) {
            var sound=door?(open?SoundEvents.IRON_DOOR_OPEN:SoundEvents.IRON_DOOR_CLOSE)
                    :(open?SoundEvents.IRON_TRAPDOOR_OPEN:SoundEvents.IRON_TRAPDOOR_CLOSE);
            w.playSound(null,p,sound,SoundSource.BLOCKS,.6f,1.25f);
            w.gameEvent(player,open?GameEvent.BLOCK_OPEN:GameEvent.BLOCK_CLOSE,p);
        }
        return true;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (player.isSpectator() || !player.mayBuild()) return InteractionResult.FAIL;
        if (!w.isClientSide && !move(w,origin(p,s),root(s),!s.getValue(OPEN),s.getValue(POWERED),player))
            return InteractionResult.FAIL;
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override protected void neighborChanged(BlockState s,Level w,BlockPos p,Block block,BlockPos q,boolean moving) {
        if (w.isClientSide || s.getValue(PARKED) || block==this) return;
        var base=origin(p,s);
        boolean power=powered(w,base,s);
        if (power!=s.getValue(POWERED)) move(w,base,root(s),power,power,null);
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (s==root(s) && s.getValue(OPEN) && s.getValue(POWERED) && !powered(w,p,s)) move(w,p,s,false,false,null);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (d==Direction.DOWN && !s.canSurvive(w,p)) return Blocks.AIR.defaultBlockState();
        return s;
    }
    @Override public BlockState playerWillDestroy(Level w,BlockPos p,BlockState s,Player player) {
        if (!w.isClientSide && player.isCreative() && w.getBlockEntity(p) instanceof Track track) track.creative=true;
        return super.playerWillDestroy(w,p,s,player);
    }
    @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
        if (next.is(this)) return;
        boolean creative=w.getBlockEntity(p) instanceof Track track && track.creative;
        super.onRemove(s,w,p,next,moving);
        var base=origin(p,s);
        // 只有轨道根块结算一次掉落，关闭时原位状态已改变，不再联动破坏
        if (!base.equals(p)) {
            if (w.getBlockState(base)==root(s)) w.destroyBlock(base,!creative);
        } else {
            if (s.hasProperty(DOOR)) erase(w,base.above(),s.setValue(DOOR,DoubleBlockHalf.UPPER));
            if (s.getValue(OPEN)) clearSlot(w,base,s);
        }
    }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Track(p,s); }

    static final class Track extends BlockEntity {
        private boolean creative;
        private long started;
        private float from;
        Track(BlockPos p,BlockState s) {
            super(TYPE.get(),p,s);
            from=s.getValue(OPEN)?1:0;
        }
        @Override public void setBlockState(BlockState s) {
            if (level!=null && level.isClientSide && s.getValue(OPEN)!=getBlockState().getValue(OPEN)) {
                from=travel(0);
                started=level.getGameTime();
            }
            super.setBlockState(s);
        }
        float travel(float partial) {
            float t=Mth.clamp((level.getGameTime()-started+partial)/7f,0,1);
            return Mth.lerp(t,from,getBlockState().getValue(OPEN)?1:0);
        }
    }
}
