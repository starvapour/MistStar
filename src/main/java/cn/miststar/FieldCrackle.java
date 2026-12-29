package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;

final class FieldCrackle extends Block implements BonemealableBlock {
    static final String TRELLIS="cracklefruit_trellis",SEEDS="cracklefruit_seeds";
    private static final int VINE=3,SETTING=6;
    static final int MATURE=SETTING+100;
    static final IntegerProperty AGE=IntegerProperty.create("age",0,MATURE);
    private static final VoxelShape FRAME=box(1,0,4,15,16,12);

    static void register(IEventBus bus) {
        Shore.parts.put(TRELLIS,Miststar.BLOCKS.register(TRELLIS,FieldCrackle::new));
        Wildlife.item(TRELLIS,()->new BlockItem(Shore.block(TRELLIS),new Item.Properties()));
        Wildlife.item(SEEDS,()->new Item(new Item.Properties()));
    }

    private FieldCrackle() {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().noCollission().strength(.5f));
        registerDefaultState(defaultBlockState().setValue(AGE,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(AGE);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return FRAME;
    }

    private static boolean tilled(LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).getBlock() instanceof FarmBlock;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return tilled(context.getLevel(),context.getClickedPos())?defaultBlockState():null;
    }

    // 地力耗尽后保留架与种子，停长直至拆架轮耕
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var soil=level.getBlockState(pos.below());
        return soil.getBlock() instanceof FarmBlock || soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK);
    }

    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState neighbor,
                                               LevelAccessor level,BlockPos pos,BlockPos other) {
        if (side==Direction.DOWN && !state.canSurvive(level,pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Wildlife.get(SEEDS)) || state.getValue(AGE)!=0 || !tilled(level,pos))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || !level.mayInteract(player,pos)) return ItemInteractionResult.FAIL;
        if (level instanceof ServerLevel server && level.getBlockState(pos)==state
                && server.setBlock(pos,state.setValue(AGE,1),UPDATE_CLIENTS)) {
            stack.consume(1,player);
            server.playSound(null,pos,SoundEvents.CROP_PLANTED,SoundSource.BLOCKS,1,1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected boolean isRandomlyTicking(BlockState state) {
        int age=state.getValue(AGE);
        return age>0 && age<SETTING;
    }

    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if (!tilled(level,pos) || !isRandomlyTicking(state) || level.getRawBrightness(pos,0)<9) return;
        boolean wet=level.getBlockState(pos.below()).getValue(FarmBlock.MOISTURE)>0;
        if (!CommonHooks.canCropGrow(level,pos,state,random.nextInt(wet?4:12)==0)) return;
        advance(state,level,pos,1);
        CommonHooks.fireCropGrowPost(level,pos,state);
    }

    @Override public boolean isValidBonemealTarget(LevelReader level,BlockPos pos,BlockState state) {
        return isRandomlyTicking(state) && tilled(level,pos);
    }

    @Override public boolean isBonemealSuccess(Level level,RandomSource random,BlockPos pos,BlockState state) { return true; }

    @Override public void performBonemeal(ServerLevel level,RandomSource random,BlockPos pos,BlockState state) {
        if (isValidBonemealTarget(level,pos,state)) advance(state,level,pos,random.nextInt(3)+2);
    }

    private void advance(BlockState state,ServerLevel level,BlockPos pos,int growth) {
        int age=Math.min(SETTING,state.getValue(AGE)+growth);
        if (level.setBlock(pos,state.setValue(AGE,age),UPDATE_CLIENTS) && age==SETTING) level.scheduleTick(pos,this,2);
    }

    // 沿用野生百裂果的百声节拍，骨粉只催长枝叶，连续响声期间只在转熟时重画
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        int age=state.getValue(AGE);
        if (age<SETTING || age>=MATURE) return;
        boolean ripe=age+1==MATURE;
        level.setBlock(pos,state.setValue(AGE,age+1),ripe?UPDATE_CLIENTS:UPDATE_INVISIBLE);
        level.playSound(null,pos,SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON,SoundSource.BLOCKS,
                ripe?.85f:.22f,.65f+random.nextFloat()*.75f);
        if (!ripe) level.scheduleTick(pos,this,2+random.nextInt(5));
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || state.getValue(AGE)!=MATURE) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player,pos)) return InteractionResult.FAIL;
        if (level instanceof ServerLevel server && level.getBlockState(pos)==state
                && server.setBlock(pos,state.setValue(AGE,VINE),UPDATE_CLIENTS)) {
            popResource(server,pos,new ItemStack(Wildlife.get(ReactiveFlora.FRUIT)));
            popResource(server,pos,new ItemStack(Wildlife.get(ReactiveFlora.SPICE)));
            if (level.getBlockState(pos.below()).getBlock() instanceof IndigoFarmland) {
                if (server.random.nextInt(48)==0) {
                    popResource(server,pos,new ItemStack(Wildlife.get(NativeCrops.GIANT_CRACKLE)));
                    Wildlife.award(player,"giant_berry");
                }
                IndigoFarmland.spent(server,pos.below());
            }
            Wildlife.award(player,"hundred_pops");
            server.playSound(null,pos,SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,SoundSource.BLOCKS,1,1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
