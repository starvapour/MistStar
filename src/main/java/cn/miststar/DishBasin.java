package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

// 1554 章。单瓶半盆，不作水源。contents=0 是空盆，1 是清水，2 至 5 分别养一至四株。
final class DishBasin extends Block {
    static final String ID="dish_bloom_stone_basin";
    static final IntegerProperty CONTENTS=IntegerProperty.create("contents",0,5);
    static final BooleanProperty DIM=DishBloom.DIM;
    static final VoxelShape STONE=Shapes.or(
            box(1,0,5,15,4.5,11),box(2,0,3,14,4.5,13),box(3,0,2,13,4.5,14),box(5,0,1,11,4.5,15));

    DishBasin() {
        super(Properties.of().strength(1.2f,4).sound(SoundType.STONE).noOcclusion().randomTicks()
                .lightLevel(s->planted(s) && s.getValue(DIM)?DishBloom.BRIGHTNESS:0));
        registerDefaultState(defaultBlockState().setValue(CONTENTS,0).setValue(DIM,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(CONTENTS,DIM); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) { return STONE; }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var base=p.below();
        return (!(w instanceof Level level) || level.dimension()!=Cocoon.KEY)
                && w.getBlockState(base).isFaceSturdy(w,base,Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState n,LevelAccessor w,BlockPos p,BlockPos q) {
        return d==Direction.DOWN && !canSurvive(s,w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static boolean planted(BlockState state) { return state.getValue(CONTENTS)>1; }
    static boolean permitted(Level w,BlockPos p,Player player,BlockState s) {
        return !player.isSpectator() && player.mayBuild() && w.mayInteract(player,p)
                && w.getBlockState(p).equals(s) && s.canSurvive(w,p);
    }
    static BlockState state(BlockState s,Level w,BlockPos p,int contents) {
        return s.setValue(CONTENTS,contents).setValue(DIM,contents>1 && DishBloom.dim(w,p));
    }
    static boolean change(ServerLevel w,BlockPos p,BlockState s,int contents,SoundEvent sound) {
        if (!w.setBlockAndUpdate(p,state(s,w,p,contents))) return false;
        if (contents>1) w.scheduleTick(p,s.getBlock(),DishBloom.INTERVAL);
        w.playSound(null,p,sound,SoundSource.BLOCKS,.65f,1.1f);
        return true;
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                        InteractionHand hand,BlockHitResult hit) {
        boolean water=stack.is(Items.POTION) && ItemStack.isSameItemSameComponents(stack,
                PotionContents.createItemStack(Items.POTION,Potions.WATER));
        boolean bottle=stack.is(Items.GLASS_BOTTLE),flower=stack.is(Wildlife.get(DishBloom.ID));
        if (!water && !bottle && !flower) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int n=s.getValue(CONTENTS);
        if (!permitted(w,p,player,s) || !player.mayUseItemAt(p,hit.getDirection(),stack)
                || (water && n!=0) || (bottle && n!=1) || (flower && (n==0 || n==5)))
            return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel world) {
            if (!change(world,p,s,bottle?0:n+1,bottle?SoundEvents.BOTTLE_FILL:water?SoundEvents.BOTTLE_EMPTY:SoundEvents.GRASS_PLACE))
                return ItemInteractionResult.FAIL;
            if (flower) {
                stack.consume(1,player);
                if (n==4) Wildlife.award(player,"hope_in_stone");
            } else if (!player.isCreative()) {
                var returned=water?new ItemStack(Items.GLASS_BOTTLE):PotionContents.createItemStack(Items.POTION,Potions.WATER);
                player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,returned));
            }
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!planted(s) || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (!permitted(w,p,player,s)) return InteractionResult.FAIL;
        if (w instanceof ServerLevel world) {
            if (!change(world,p,s,s.getValue(CONTENTS)-1,SoundEvents.GRASS_BREAK)) return InteractionResult.FAIL;
            if (!player.isCreative()) player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DishBloom.ID)));
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving) {
        if (!w.isClientSide && !old.is(this) && planted(s)) w.scheduleTick(p,this,DishBloom.INTERVAL);
    }
    @Override protected boolean isRandomlyTicking(BlockState s) { return planted(s); }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!w.getBlockTicks().hasScheduledTick(p,this)) tick(s,w,p,r);
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p).equals(s) || !planted(s)) return;
        var next=state(s,w,p,s.getValue(CONTENTS));
        if (!next.equals(s)) w.setBlock(p,next,UPDATE_CLIENTS);
        w.scheduleTick(p,this,DishBloom.INTERVAL);
    }
}
