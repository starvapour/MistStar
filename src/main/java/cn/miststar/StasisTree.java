package cn.miststar;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class StasisTree extends Block implements HarvestTempo.Growth {
    static final String ID="stasis_tree", LOG=ID+"_log", LEAVES=ID+"_leaves", SEED=ID+"_sapling";
    static final String BOARD=ID+"_planks", FRAME=ID+"_frame", AMBER=ID+"_amber";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty PART=IntegerProperty.create("part",0,5), CURE=IntegerProperty.create("cure",0,2);
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:moonlight_forest");
    private static final TreeForms FORMS=new TreeForms(ID,"upright","offset","fork");
    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG).strength(3.5f,5))));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Shore.parts.put(FRAME,Miststar.BLOCKS.register(FRAME,StasisTree::new));
        Wildlife.item(AMBER,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    StasisTree() {
        super(Properties.of().sound(SoundType.WOOD).strength(3.5f,5).noOcclusion().randomTicks().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(PART,0).setValue(CURE,0).setValue(FACE,Direction.SOUTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART,CURE,FACE); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) { FORMS.place(p,form,turns,put); }
    static boolean wild(WorldGenLevel w,BlockPos p) {
        return w.getBiome(p).is(HOME) && w.isEmptyBlock(p) && Grove.grow(w,p,ID,w.getRandom().nextInt(3));
    }
    static void arch(BlockPos start,Direction along,int cure,BiConsumer<BlockPos,BlockState> put) {
        for (int i=0;i<=1;i++) {
            var foot=start.relative(along,3*i);
            var inward=i==0?along:along.getOpposite();
            var s=Shore.block(FRAME).defaultBlockState().setValue(FACE,inward.getClockWise());
            put.accept(foot,s);
            put.accept(foot.above(),i==0?s.setValue(PART,5).setValue(CURE,cure):s.setValue(PART,1));
            put.accept(foot.above(2),s.setValue(PART,2));
            put.accept(foot.above(3),s.setValue(PART,3));
            put.accept(foot.above(3).relative(inward),s.setValue(PART,4));
        }
    }
    static boolean soil(LevelReader w,BlockPos p) {
        var below=w.getBlockState(p.below());
        return below.is(BlockTags.DIRT) && below.isFaceSturdy(w,p.below(),Direction.UP);
    }
    static boolean train(ServerPlayer player,BlockPos p,Direction d,boolean admin) {
        var w=player.serverLevel();
        var end=p.relative(d,3);
        if (!player.mayBuild() || !w.hasChunkAt(p) || !w.hasChunkAt(end) || !soil(w,p) || !soil(w,end)) return false;
        for (int i=0;i<4;i++) for (int y=0;y<=3;y++) {
            var q=p.relative(d,i).above(y);
            if (!w.hasChunkAt(q) || w.isOutsideBuildHeight(q) || !w.mayInteract(player,q)) return false;
            if (!admin && y==0 && (i==0 || i==3)) {
                if (!w.getBlockState(q).is(Shore.block(SEED))) return false;
            } else if (!w.isEmptyBlock(q)) return false;
        }
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        arch(p,d,admin?2:1,plan::put);
        for (var e:plan.entrySet()) if (!w.isUnobstructed(e.getValue(),e.getKey(),CollisionContext.empty())) return false;
        plan.forEach((q,s)->w.setBlock(q,s,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE));
        return true;
    }
    static ItemInteractionResult shape(ItemStack stack,Level w,BlockPos pos,Player player,InteractionHand hand) {
        if (!stack.is(Items.SHEARS) || !player.mayBuild() || player.isSpectator()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer sp) {
            for (int i=0;i<4;i++) {
                var d=Direction.from2DDataValue(player.getDirection().get2DDataValue()+i);
                if (!train(sp,pos,d,false)) continue;
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                w.playSound(null,pos,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.8f,.8f);
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.FAIL;
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    static boolean admin(ServerPlayer player,BlockPos p) {
        if (player.isShiftKeyDown()) return train(player,p,player.getDirection(),true);
        var w=player.serverLevel();
        if (!w.hasChunkAt(p) || !soil(w,p)) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(p,w.random.nextInt(3),w.random.nextInt(4),plan::put);
        for (var q:plan.keySet()) if (w.isOutsideBuildHeight(q) || !w.hasChunkAt(q) || !w.mayInteract(player,q)
                || !w.isEmptyBlock(q) && !w.getBlockState(q).is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        plan.forEach((q,s)->w.setBlock(q,s,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE));
        return true;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        int k=s.getValue(PART);
        var d=s.getValue(FACE).getCounterClockWise();
        if (k==4) return d.getAxis()==Direction.Axis.X?box(0,6,5,16,12,11):box(5,6,0,11,12,16);
        if (k==3) return switch(d) {
            case NORTH -> box(5,0,0,11,11,11);
            case SOUTH -> box(5,0,5,11,11,16);
            case EAST -> box(5,0,5,16,11,11);
            default -> box(0,0,5,11,11,11);
        };
        var stem=box(4,0,4,12,16,12);
        return k==0?Shapes.or(stem,box(2,0,3,14,3,13)):stem;
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        int k=s.getValue(PART);
        if (k==0) return soil(w,p);
        var support=k==4?p.relative(s.getValue(FACE).getClockWise()):p.below();
        var below=w.getBlockState(support);
        if (!below.is(this) || below.getValue(FACE)!=s.getValue(FACE)) return false;
        int other=below.getValue(PART);
        return switch(k) {
            case 1,5 -> other==0;
            case 2 -> other==1 || other==5;
            case 3 -> other==2;
            default -> other==3;
        };
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return s.canSurvive(w,p)?s:Blocks.AIR.defaultBlockState();
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (s.getValue(PART)!=5 || !s.canSurvive(w,p)) return false;
        if (stage>s.getValue(CURE)) w.setBlock(p,s.setValue(CURE,stage),UPDATE_CLIENTS);
        return true;
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (s.getValue(PART)==5 && s.getValue(CURE)<2 && s.canSurvive(w,p) && r.nextInt(3)==0 && !HarvestTempo.growing(w,p,this))
            w.setBlock(p,s.cycle(CURE),UPDATE_CLIENTS);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit) {
        if (s.getValue(PART)!=5 || !held.is(Items.BRUSH)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (s.getValue(CURE)!=2) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.amber");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && w.getBlockState(p)==s && w.setBlock(p,s.setValue(CURE,0),UPDATE_CLIENTS)) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.TOUGH);
            held.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(AMBER)));
            Wildlife.award(player,"held_in_time");
            w.playSound(null,p,SoundEvents.WOOD_HIT,SoundSource.BLOCKS,.7f,1.2f);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
