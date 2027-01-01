package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class Frontier extends TreePart implements HarvestTempo.Growth {
    static final String SAND="sandcastle_tree", GLOW="glimmerstripe_tree", GRASS="dune_pattern_grass";
    private static final String[] CASTLE={"foot","stem","base_crown","upper_crown","summit","wing_mid","wing_tip","raised_flower"};
    private static final String[] BARK={"shaft_0","shaft_1","shaft_2","shaft_3","twist_stub","tip_stub"};
    final boolean sand;
    final int index;
    private Frontier(boolean sand,int index) {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().randomTicks().strength(index>=4?.4f:2)
                .hasPostProcess((s,w,p)->!sand && index>=4));
        this.sand=sand;
        this.index=index;
        registerDefaultState(defaultBlockState().setValue(Grove.MATURE,false));
    }

    static void register() {
        for (var family:List.of(CASTLE,BARK)) {
            boolean sand=family==CASTLE;
            for (int i=0;i<family.length;i++) {
                var id=(sand?SAND:GLOW)+"_"+family[i];
                int index=i;
                Shore.parts.put(id,Miststar.BLOCKS.register(id,()->new Frontier(sand,index)));
            }
        }
        Shore.parts.put(GRASS,Miststar.BLOCKS.register(GRASS,DuneGrass::new));
        Wildlife.item(SAND+"_blossom",()->new Item(new Item.Properties()));
        Wildlife.item(GLOW+"_resin",()->new HoneycombItem(new Item.Properties()));
        Wildlife.item(GRASS+"_specimen",()->new Item(new Item.Properties()));
        for (var id:List.of(SAND,GLOW,GRASS)) Miststar.FEATURES.register(id,()->new Shore(id));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(BlockStateProperties.HORIZONTAL_FACING,Grove.MATURE);
    }
    private static BlockState castle(int n,Direction facing) {
        return Shore.block(SAND+"_"+CASTLE[n]).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing);
    }
    private static BlockState bark(int n) { return Shore.block(GLOW+"_"+BARK[n]).defaultBlockState(); }

    // Curved branch and young shoot point west and south on an unrotated tree.
    // Keep the same north default for existing cells and copied PieceItem states.
    static Direction outward(int index,Direction facing) {
        return index==4?facing.getCounterClockWise():facing.getOpposite();
    }
    private static Direction facing(int index,Direction out) {
        return index==4?out.getClockWise():out.getOpposite();
    }
    private static BlockState shoot(int n,Direction out) {
        return bark(n).setValue(BlockStateProperties.HORIZONTAL_FACING,facing(n,out));
    }
    private boolean blade() { return !sand && index>=4; }
    private Direction anchor(BlockState state) {
        return outward(index,state.getValue(BlockStateProperties.HORIZONTAL_FACING)).getOpposite();
    }
    private static boolean attached(BlockState other) {
        return other.getBlock() instanceof Frontier trunk && trunk.barbed();
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        if (!blade()) return super.canSurvive(s,w,p);
        var q=p.relative(anchor(s));
        return w.hasChunkAt(q) && attached(w.getBlockState(q));
    }
    // 普通砍伐会通知邻格，生成阶段的替换则在区块后处理时按同一方向复核。
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (blade() && d==anchor(s) && !attached(other)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(s,d,other,w,p,q);
    }
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        if (sand || index<4) return super.getStateForPlacement(context);
        var face=context.getClickedFace();
        if (!face.getAxis().isHorizontal()) face=context.getHorizontalDirection();
        return shoot(index,face);
    }
    @Override protected BlockState rotate(BlockState state,Rotation r) {
        if (sand || index<4) return super.rotate(state,r);
        var property=BlockStateProperties.HORIZONTAL_FACING;
        return state.setValue(property,r.rotate(state.getValue(property)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror m) {
        if (sand || index<4) return super.mirror(state,m);
        return rotate(state,m.getRotation(outward(index,state.getValue(BlockStateProperties.HORIZONTAL_FACING))));
    }
    // Cached selection outlines only. Touch damage and collision remain on the trunk.
    private static final class LeafOutline {
        private static final VoxelShape[][] SHAPES=new VoxelShape[2][4];
        static {
            int[][][] parts={
                {{7,10,8,9,3,4},{5,12,8,9,4,5},{4,14,8,9,5,6},{3,14,8,9,6,7},{2,15,8,9,7,8},{2,15,8,9,8,9},{1,14,8,9,9,10},{1,14,8,9,10,11},{2,14,8,9,11,12},{2,13,8,9,12,13},{3,12,8,9,13,14},{4,11,8,9,14,15},{6,9,8,9,15,16},{6,10,6,8,0,3},{7,10,6,8,3,5},{8,10,7,8,5,8},{8,9,7,8,8,11}},
                {{6,9,8,9,3,4},{5,11,8,9,4,5},{4,12,8,9,5,6},{3,13,8,9,6,7},{3,13,8,9,7,8},{3,14,8,9,8,9},{4,14,8,9,9,10},{4,13,8,9,10,11},{5,13,8,9,11,12},{6,12,8,9,12,13},{7,11,8,9,13,14},{8,10,8,9,14,15},{7,10,6,8,0,2},{6,9,6,8,2,4},{7,9,7,8,4,7},{8,9,7,8,7,9}}
            };
            for (int part=0;part<2;part++) for (var dir:Direction.Plane.HORIZONTAL) {
                VoxelShape shape=Shapes.empty();
                for (var r:parts[part]) {
                    int x=r[0],X=r[1],z=r[4],Z=r[5];
                    for (var d=Direction.SOUTH;d!=dir;d=d.getClockWise()) {
                        int next=16-Z,end=16-z;
                        z=x; Z=X; x=next; X=end;
                    }
                    shape=Shapes.or(shape,box(x,r[2],z,X,r[3],Z));
                }
                SHAPES[part][dir.get2DDataValue()]=shape;
            }
        }
    }


    static void structure(BlockPos base,boolean sand,BiConsumer<BlockPos,BlockState> put) {
        if (!sand) {
            for (int h=0;h<4;h++) put.accept(base.above(h),bark(h).setValue(Grove.MATURE,h==0));
            put.accept(base.above(2).west(),shoot(4,Direction.WEST));
            put.accept(base.above(3).south(),shoot(5,Direction.SOUTH));
            return;
        }
        for (int h=0;h<4;h++) put.accept(base.above(h),castle(h,Direction.SOUTH).setValue(Grove.MATURE,h==0));
        var leaf=Shore.block(SAND+"_leaves").defaultBlockState();
        put.accept(base.above(4),leaf.setValue(LeavesBlock.DISTANCE,1));
        for (var d:Direction.Plane.HORIZONTAL) {
            var joint=base.above(2).relative(d);
            var facing=d.getClockWise();
            put.accept(joint,leaf.setValue(LeavesBlock.DISTANCE,1));
            put.accept(joint.relative(d),leaf.setValue(LeavesBlock.DISTANCE,2));
            put.accept(joint.above(),castle(7,facing));
            put.accept(joint.relative(d.getClockWise()),leaf.setValue(LeavesBlock.DISTANCE,2));
        }
    }
    static boolean grow(LevelAccessor world,BlockPos base,boolean sand,boolean wild) {
        if (!sand && !world.hasChunkAt(base)) return false;
        var bed=world.getBlockState(base.below());
        if (!(sand?dry(bed):bed.is(BlockTags.DIRT))) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,sand,plan::put);
        var previous=sand?null:new LinkedHashMap<BlockPos,BlockState>();
        for (var p:plan.keySet()) {
            if (world.isOutsideBuildHeight(p) || !sand && (!world.hasChunkAt(p) || !Shore.canWrite(world,p))) return false;
            var old=world.getBlockState(p);
            if ((wild || !p.equals(base)) && !old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES)) return false;
            if (!sand) previous.put(p,old);
        }
        if (sand) plan.forEach((p,s)->world.setBlock(p,s,UPDATE_CLIENTS));
        else for (var entry:plan.entrySet()) {
            var p=entry.getKey();
            var state=entry.getValue();
            if (previous.get(p)==state) continue;
            if (!state.canSurvive(world,p) || !world.setBlock(p,state,UPDATE_CLIENTS)) {
                // 树干先于叶柄写入。若中途被拒绝，仅撤回本次已落下且未被替换的部分。
                for (var q:previous.reversed().keySet())
                    if (world.getBlockState(q)==plan.get(q) && previous.get(q)!=plan.get(q))
                        world.setBlock(q,previous.get(q),UPDATE_CLIENTS);
                return false;
            }
        }
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        // 收获冷却结束，无需额外生长刻
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (blade()) {
            // 旧区块及跳过邻格通知的编辑只查叶柄根部，不为此加载相邻区块。
            var q=p.relative(anchor(s));
            if (w.hasChunkAt(q) && !attached(w.getBlockState(q))) w.removeBlock(p,false);
            return;
        }
        if (index==0 && w.isEmptyBlock(p.above()) && r.nextInt(4)==0) grow(w,p,sand,false);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (index<4) return Shapes.block();
        if (sand) return box(1,0,1,15,14,15);
        var out=outward(index,s.getValue(BlockStateProperties.HORIZONTAL_FACING));
        return LeafOutline.SHAPES[index-4][out.get2DDataValue()];
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return index>=4?Shapes.empty():sand?Shapes.block():box(1,0,1,15,16,15);
    }
    boolean barbed() { return !sand && index<4; }

    @Override public PathType getBlockPathType(BlockState state,BlockGetter level,BlockPos pos,Mob mob) {
        return barbed()?PathType.DAMAGE_OTHER:super.getBlockPathType(state,level,pos,mob);
    }

    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity entity) {
        if (barbed() && !w.isClientSide && entity instanceof LivingEntity target
                && target.hurt(MistDamage.GLIMMER_BARBS.source(w),4)) {
            Conditions.shock(target,null,30);
            if (target instanceof LanxingNpc npc) npc.defense.backAway(p);
        }
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        return w.getBlockState(p.below()).is(sand?Shore.block(SAND+"_leaves"):bark(0).getBlock());
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (index!=(sand?7:1) || !player.getMainHandItem().is(Items.SHEARS)) return InteractionResult.PASS;
        if (w instanceof ServerLevel server && !HarvestTempo.waiting(server,p,this,player,
                sand?"message.miststar.harvest.plant.blossom":"message.miststar.harvest.plant.glimmer")) {
            if (!w.getBlockState(p.below()).is(sand?Shore.block(SAND+"_leaves"):bark(0).getBlock()))
                return InteractionResult.PASS;
            popResource(w,p,new ItemStack(Wildlife.get(sand?SAND+"_blossom":GLOW+"_resin")));
            player.getMainHandItem().hurtAndBreak(1,player,EquipmentSlot.MAINHAND);
            HarvestTempo.start(server,p,sand?HarvestTempo.Cycle.SOFT:HarvestTempo.Cycle.TOUGH);
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }

    private static boolean dry(BlockState soil) {
        return soil.is(BlockTags.SAND) || soil.is(Blocks.BASALT) || soil.is(Blocks.SMOOTH_BASALT);
    }
    static final class DuneGrass extends BushBlock {
        DuneGrass() { super(Properties.ofFullCopy(Blocks.FERN).offsetType(OffsetType.NONE)); }
        @Override protected com.mojang.serialization.MapCodec<DuneGrass> codec() { return com.mojang.serialization.MapCodec.unit(this); }
        @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) { return dry(s) || s.is(BlockTags.DIRT); }
    }

    static boolean patch(LevelAccessor w,BlockPos p) {
        if (!w.isEmptyBlock(p) || !dry(w.getBlockState(p.below()))) return false;
        var tuft=Shore.block(GRASS).defaultBlockState();
        // 高于海平面的明水作为内陆淡水代理，找不到就只放一株
        if (p.getY()>w.getSeaLevel()+1) {
            for (var d:Direction.Plane.HORIZONTAL) {
                for (int i=5;i<=8;i++) {
                    var water=p.relative(d,i).below();
                    if (!w.getBlockState(water).is(Blocks.WATER) || !w.isEmptyBlock(water.above())) continue;
                    var plan=new ArrayList<BlockPos>();
                    for (int j=0;j<5;j++) for (int k=-j/2;k<=j/2;k++) {
                        var q=p.relative(d,2-j).relative(d.getClockWise(),k);
                        if (w.isEmptyBlock(q) && dry(w.getBlockState(q.below()))) plan.add(q);
                    }
                    if (plan.size()==13) {
                        plan.forEach(q->w.setBlock(q,tuft,2));
                        return true;
                    }
                }
            }
        }
        return w.setBlock(p,tuft,2);
    }
}
