package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class SaplingNursery extends BushBlock implements BonemealableBlock {
    static final List<String> TREES=List.of(CrackleCrown.ID,Chimepipe.ID,InvertedRoot.ID,Ironbark.ID,
            ThawTree.ID,VaporTree.ID);
    private static final IntegerProperty STAGE=BlockStateProperties.STAGE;
    private static final int WRITE=UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private final String tree;

    static void register() {
        for (var id:TREES) {
            String name=id+"_sapling";
            Shore.parts.put(name,Miststar.BLOCKS.register(name,()->new SaplingNursery(id)));
            Wildlife.item(name,()->new BlockItem(Shore.block(name),new Item.Properties()));
        }
    }

    private SaplingNursery(String tree) {
        super(Properties.ofFullCopy(Blocks.OAK_SAPLING).randomTicks());
        this.tree=tree;
        registerDefaultState(defaultBlockState().setValue(STAGE,0));
    }
    @Override protected MapCodec<? extends BushBlock> codec() { return MapCodec.unit(this); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(STAGE); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext c) {
        return box(2,0,2,14,tree.equals(InvertedRoot.ID)?7:13,14);
    }
    @Override protected boolean mayPlaceOn(BlockState soil,BlockGetter w,BlockPos p) {
        if (tree.equals(InvertedRoot.ID)) return soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK);
        if (tree.equals(ThawTree.ID) && soil.is(Shore.block(ThawTree.SOIL))) return true;
        if (tree.equals(Chimepipe.ID) && w instanceof LevelReader level && Chimepipe.ledge(level,p.above())) return true;
        return soil.is(BlockTags.DIRT) && soil.isFaceSturdy(w,p,Direction.UP);
    }

    private boolean suitable(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p) || !mayPlaceOn(w.getBlockState(p.below()),w,p.below())) return false;
        if (tree.equals(InvertedRoot.ID)) return true;
        if (tree.equals(VaporTree.ID)) return CanopyGrowth.humid(w,p);
        if (tree.equals(ThawTree.ID)) {
            var fuel=w.getBlockState(p.below(2));
            if (!fuel.is(Blocks.COAL_BLOCK) && !fuel.is(Blocks.COAL_ORE) && !fuel.is(Blocks.DEEPSLATE_COAL_ORE)) return false;
        }
        return w.getMaxLocalRawBrightness(p.above())>=9;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level w,BlockPos p,
            Player player,InteractionHand hand,BlockHitResult hit) {
        if (stack.is(Items.BONE_MEAL) && !suitable(w,p)) {
            if (!w.isClientSide) player.displayClientMessage(Component.translatable("message.miststar.nursery.soil."+tree),true);
            return ItemInteractionResult.sidedSuccess(w.isClientSide);
        }
        return super.useItemOn(stack,state,w,p,player,hand,hit);
    }
    @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState state) { return suitable(w,p); }
    @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState state) {
        return r.nextFloat()<(tree.equals(Chimepipe.ID)?.2f:.45f);
    }
    @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState state) {
        if (w.getBlockState(p)!=state || !suitable(w,p)) return;
        if (state.getValue(STAGE)==0) w.setBlock(p,state.cycle(STAGE),UPDATE_CLIENTS);
        else grow(w,p,state,r);
    }
    @Override protected void randomTick(BlockState state,ServerLevel w,BlockPos p,RandomSource r) {
        if (r.nextInt(tree.equals(Chimepipe.ID)?21:7)==0) performBonemeal(w,r,p,state);
    }

    private void grow(ServerLevel w,BlockPos p,BlockState state,RandomSource r) {
        if (!w.setBlock(p,Blocks.AIR.defaultBlockState(),WRITE)) return;
        boolean planted=false;
        try {
            planted=switch (tree) {
                case CrackleCrown.ID,VaporTree.ID -> CanopyGrowth.grow(w,p,tree,r);
                case Ironbark.ID,ThawTree.ID,InvertedRoot.ID -> SpecialGrowth.grow(w,p,tree,r);
                case Chimepipe.ID -> {
                    var plan=new LinkedHashMap<BlockPos,BlockState>();
                    Chimepipe.structure(p,r.nextInt(3),r.nextInt(4),plan::put);
                    yield place(w,plan);
                }
                default -> throw new IllegalStateException(tree);
            };
        } finally {
            if (!planted) w.setBlock(p,state,WRITE);
        }
        if (planted) NativeMeadow.treeGrown(w,p,r);
    }

    static boolean place(ServerLevel w,Map<BlockPos,BlockState> plan) {
        return place(w,plan,(pos,old)->old.isAir());
    }

    static boolean place(ServerLevel w,Map<BlockPos,BlockState> plan,BiPredicate<BlockPos,BlockState> replace) {
        var before=new LinkedHashMap<BlockPos,BlockState>();
        for (var entry:plan.entrySet()) {
            var p=entry.getKey();
            if (w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p) || !w.hasChunkAt(p)) return false;
            var old=w.getBlockState(p);
            if (old.hasBlockEntity() || !replace.test(p,old) || !w.isUnobstructed(entry.getValue(),p,CollisionContext.empty())
                    || !w.getEntities((net.minecraft.world.entity.Entity)null,new net.minecraft.world.phys.AABB(p),e->e.isAlive() && !e.isSpectator()).isEmpty()) return false;
            before.put(p,old);
        }
        for (var entry:plan.entrySet()) {
            if (!w.setBlock(entry.getKey(),entry.getValue(),WRITE)) {
                for (var old:before.entrySet()) {
                    if (old.getKey().equals(entry.getKey())) break;
                    w.setBlock(old.getKey(),old.getValue(),WRITE);
                }
                return false;
            }
        }
        return true;
    }
}
