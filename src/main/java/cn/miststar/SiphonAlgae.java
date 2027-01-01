package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** 第719、734章。希维号外壁的附着斑，只取薄层，不在方块上演化出包围恒星的成熟体。 */
public final class SiphonAlgae extends Block implements HarvestTempo.Growth {
    static final String ID="siphon_algae", FILM="siphon_algae_film", LAMINATE="siphon_algae_laminate";
    static final DirectionProperty FACE=BlockStateProperties.FACING;
    static final IntegerProperty GROWTH=IntegerProperty.create("growth",0,2);
    static final int THICK=2;

    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,SiphonAlgae::new));
        Wildlife.item(FILM,()->new Item(new Item.Properties()));
        Wildlife.item(LAMINATE,()->new Item(new Item.Properties()));
    }
    SiphonAlgae() {
        super(Properties.of().noCollission().noOcclusion().strength(.3f).randomTicks()
                .sound(SoundType.MOSS).pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.UP).setValue(GROWTH,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,GROWTH); }
    static BlockState patch(Direction face,int growth) {
        return Shore.block(ID).defaultBlockState().setValue(FACE,face).setValue(GROWTH,growth);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        // 两种分枝共享附着面，取同龄外接范围。模型绕方块中心先转 X 再转 Y。
        int stage=s.getValue(GROWTH),h=1+stage;
        int a=stage==0?8:stage==1?6:2,b=stage==0?6:stage==1?4:2;
        int x=stage==2?14:13,z=stage==2?14:11;
        return switch (s.getValue(FACE)) {
            case UP    -> box(a,0,b,x,h,z);
            case DOWN  -> box(a,16-h,16-z,x,16,16-b);
            case NORTH -> box(a,b,16-h,x,z,16);
            case EAST  -> box(0,b,a,h,z,x);
            case SOUTH -> box(16-x,b,0,16-a,z,h);
            case WEST  -> box(16-h,b,16-x,16,z,16-a);
        };
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        if (w instanceof Level level && level.dimension()==Cocoon.KEY) return false;
        var face=s.getValue(FACE);
        var support=p.relative(face.getOpposite());
        return w.getBlockState(support).isFaceSturdy(w,support,face);
    }
    private static BlockState place(Level w,BlockPos p,Direction face) {
        if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.hasChunkAt(p.relative(face.getOpposite()))
                || !w.isEmptyBlock(p)) return null;
        var s=patch(face,0);
        return s.canSurvive(w,p)?s:null;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return place(c.getLevel(),c.getClickedPos(),c.getClickedFace());
    }
    static boolean admin(ServerPlayer player,BlockHitResult hit) {
        var w=player.serverLevel();
        var p=hit.getBlockPos().relative(hit.getDirection());
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,hit.getBlockPos()) || !w.mayInteract(player,p)) return false;
        var s=place(w,p,hit.getDirection());
        return s!=null && w.setBlockAndUpdate(p,s);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        return d==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected boolean isRandomlyTicking(BlockState s) { return s.getValue(GROWTH)<THICK; }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(w,p,s,placer,stack);
        if (w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!s.canSurvive(w,p)) return false;
        if (stage>s.getValue(GROWTH)) w.setBlock(p,s.setValue(GROWTH,stage),UPDATE_CLIENTS);
        return true;
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        int stage=s.getValue(GROWTH);
        // 接触同化极慢，只改变本格的覆盖与厚度，不破坏基底或相邻方块。
        if (stage<THICK && w.getBlockState(p).equals(s) && s.canSurvive(w,p) && !HarvestTempo.growing(w,p,this))
            w.setBlock(p,s.setValue(GROWTH,stage+1),UPDATE_CLIENTS);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,
                                                         Player player,InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (s.getValue(GROWTH)!=THICK) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.film");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server) {
            if (!w.getBlockState(p).equals(s) || !s.canSurvive(w,p) || !server.setBlockAndUpdate(p,s.setValue(GROWTH,0)))
                return ItemInteractionResult.FAIL;
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            if (!player.hasInfiniteMaterials()) {
                popResource(w,p,new ItemStack(Wildlife.get(FILM)));
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                if (player instanceof ServerPlayer sp) Wildlife.award(sp,"black_cutting");
            }
            server.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.65f,.9f);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
