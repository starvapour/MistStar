package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class SnowMembrane extends Block {
    static final String ID="snow_membrane",SAMPLE="snow_membrane_mucilage_sample";
    private static final BooleanProperty OPEN=BlockStateProperties.OPEN;
    private static final VoxelShape LEAF=box(0,12,0,16,14,16);
    private static final VoxelShape ROOT=box(3,0,3,13,13,13);
    private static final VoxelShape CLOSED=Shapes.or(ROOT,LEAF);

    static final IntegerProperty STRATUM=IntegerProperty.create("stratum",0,3);
    static final int SINGLE=0,FOOT=1,WALL=2,MOUTH=3;
    private static final VoxelShape CANOPY=box(0,14,0,16,16,16);
    private static final VoxelShape MEMBRANE=Shapes.or(box(0,0,0,.5,16,16),box(15.5,0,0,16,16,16));
    private static final VoxelShape BASE=box(0,0,0,16,4,16);
    private static final VoxelShape CAP=Shapes.or(MEMBRANE,CANOPY),ANCHOR=Shapes.or(MEMBRANE,BASE);

    SnowMembrane() {
        super(Properties.of().strength(.25f).sound(SoundType.SNOW).noOcclusion().dynamicShape()
                .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(OPEN,false).setValue(STRATUM,SINGLE));
    }
    static BlockState piece(int part,boolean open) {
        return Shore.block(ID).defaultBlockState().setValue(STRATUM,part).setValue(OPEN,open);
    }
    private static boolean top(BlockState s) {
        return s.getValue(STRATUM)==SINGLE || s.getValue(STRATUM)==MOUTH;
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(OPEN,STRATUM); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch (s.getValue(STRATUM)) {
            case FOOT -> ANCHOR;
            case WALL -> MEMBRANE;
            case MOUTH -> s.getValue(OPEN)?MEMBRANE:CAP;
            default -> s.getValue(OPEN)?ROOT:CLOSED;
        };
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (s.getValue(STRATUM)==FOOT) return BASE;
        if (s.getValue(OPEN) || s.getValue(STRATUM)==WALL) return Shapes.empty();
        return s.getValue(STRATUM)==MOUTH?CANOPY:LEAF;
    }
    @Override protected VoxelShape getBlockSupportShape(BlockState s,BlockGetter w,BlockPos p) {
        return Shapes.empty();
    }
    private boolean matches(BlockState s,int part) { return s.is(this) && s.getValue(STRATUM)==part; }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var below=w.getBlockState(p.below());
        return switch (s.getValue(STRATUM)) {
            case MOUTH -> matches(below,WALL);
            case WALL -> matches(below,FOOT) && matches(w.getBlockState(p.above()),MOUTH);
            case FOOT -> below.isFaceSturdy(w,p.below(),Direction.UP) && matches(w.getBlockState(p.above()),WALL);
            default -> below.isFaceSturdy(w,p.below(),Direction.UP);
        };
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        return d.getAxis()==Direction.Axis.Y && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState s,net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        return top(s)?super.getDrops(s,params):java.util.List.of();
    }

    private static boolean substrate(BlockState s) {
        return s.is(Blocks.SNOW_BLOCK) || s.is(BlockTags.ICE) || s.is(Blocks.GRASS_BLOCK)
                || s.is(Blocks.DIRT) || s.is(Blocks.STONE);
    }
    private static boolean shaft(WorldGenLevel w,BlockPos p) {
        // 同一柱内用天然土冰或现有干缝，近边界不读取相邻区块
        if ((p.getX()&15)==0 || (p.getX()&15)==15 || (p.getZ()&15)==0 || (p.getZ()&15)==15
                || w.isOutsideBuildHeight(p.below(3)) || !substrate(w.getBlockState(p.below(3)))) return false;
        for (int depth=0;depth<=2;depth++) {
            var q=p.below(depth);
            var old=w.getBlockState(q);
            if (!w.ensureCanWrite(q) || !old.isAir() && !substrate(old)) return false;
            for (var side:Direction.Plane.HORIZONTAL) if (!substrate(w.getBlockState(q.relative(side)))) return false;
        }
        return true;
    }
    static boolean admin(net.minecraft.server.level.ServerPlayer player,BlockPos floor) {
        var w=player.serverLevel();
        if (!player.mayBuild() || player.isSpectator() || !w.hasChunkAt(floor)
                || !w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP)) return false;
        for (int i=1;i<=3;i++) {
            var q=floor.above(i);
            if (w.isOutsideBuildHeight(q) || !w.mayInteract(player,q) || !w.isEmptyBlock(q)) return false;
        }
        if (!w.noCollision(new AABB(floor.above(3)))) return false;
        return plant(w,floor.above(3));
    }
    private static boolean plant(WorldGenLevel w,BlockPos p) {
        int flags=UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE;
        w.setBlock(p.below(2),piece(FOOT,false),flags);
        w.setBlock(p.below(),piece(WALL,false),flags);
        return w.setBlock(p,piece(MOUTH,false),flags);
    }
    static boolean fissure(WorldGenLevel w,BlockPos surface) {
        var p=surface.below();
        if (w.getBlockState(p).is(Blocks.SNOW)) p=p.below();
        var old=w.getBlockState(p);
        if (!w.ensureCanWrite(p) || !substrate(old) && !old.isAir()) return false;
        var cover=w.getBlockState(p.above());
        if (!cover.isAir() && !cover.is(Blocks.SNOW)) return false;
        boolean deep=shaft(w,p);
        if (!deep && (old.isAir() || !piece(SINGLE,false).canSurvive(w,p))) return false;
        if (cover.is(Blocks.SNOW)) w.setBlock(p.above(),Blocks.AIR.defaultBlockState(),UPDATE_CLIENTS);
        if (!deep) return w.setBlock(p,piece(SINGLE,false),UPDATE_CLIENTS);
        return plant(w,p);
    }

    private boolean retract(ServerLevel w,BlockPos p,BlockState s,int ticks) {
        if (!top(s) || w.getBlockState(p)!=s || !w.setBlock(p,s.setValue(OPEN,true),UPDATE_ALL)) return false;
        w.scheduleTick(p,this,ticks);
        w.playSound(null,p,SoundEvents.SNOW_BREAK,SoundSource.BLOCKS,.55f,1.35f);
        return true;
    }

    @Override public void stepOn(Level w,BlockPos p,BlockState s,Entity e) {
        if (w instanceof ServerLevel server && !s.getValue(OPEN) && e instanceof LivingEntity && !e.isSpectator())
            retract(server,p,s,60);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!top(s) || !s.getValue(OPEN)) return;
        // 等到叶面没有生物占位才展开
        var leaf=s.getValue(STRATUM)==MOUTH?CANOPY.bounds().move(p):new AABB(p);
        if (!w.getEntitiesOfClass(LivingEntity.class,leaf,e->!e.isSpectator()).isEmpty()) w.scheduleTick(p,this,20);
        else w.setBlock(p,s.setValue(OPEN,false),UPDATE_ALL);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                        InteractionHand hand,BlockHitResult hit) {
        if (!top(s) || !stack.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || !w.mayInteract(player,p) || player.isSpectator()) return ItemInteractionResult.FAIL;
        boolean waiting=HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.snow");
        if (s.getValue(OPEN)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (w instanceof ServerLevel server && !waiting && retract(server,p,s,60)) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            Wildlife.award(player,"under_the_snow");
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SAMPLE)));
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
