package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import cn.miststar.weather.WeatherKind;

/** Wind-blown stone chips. Can mask a hunting mouse's hearing, never push or hurt nearby mobs. */
final class StoneStrings extends Block {
    static final String ID="stripe_tree_branch_stone_strings";
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty RINGING=BlockStateProperties.POWERED;
    private static final VoxelShape NS=box(1.5,2.5,3.5,14.5,16,12.5), EW=box(3.5,2.5,1.5,12.5,16,14.5);
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,StoneStrings::new));
    }
    private StoneStrings() {
        super(Properties.of().strength(.5f).randomTicks().noCollission().noOcclusion().sound(SoundType.WOOD));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(RINGING,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {b.add(FACING,RINGING);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return s.getValue(FACING).getAxis()==Direction.Axis.Z?NS:EW;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var s=defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite());
        return s.canSurvive(ctx.getLevel(),ctx.getClickedPos())?s:null;
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) {return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m) {return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var support=w.getBlockState(p.above());
        return support.is(Miststar.STRIPE_LOG.get()) || support.is(Miststar.STRIPE_LEAVES.get()) ||
                support.is(Miststar.STRIPE_PLANKS.get());
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if(d==Direction.UP && !canSurvive(s,w,p))return Blocks.AIR.defaultBlockState();
        return super.updateShape(s,d,other,w,p,q);
    }
    static boolean frozen(ServerLevel w,BlockPos p) {
        for(var d:Direction.values()) {
            var q=p.relative(d);
            if(w.hasChunkAt(q) && (w.getBlockState(q).is(BlockTags.ICE) || w.getBlockState(q).is(Blocks.POWDER_SNOW)))return true;
        }
        return LocalWeather.at(w,p.above(2)).get(WeatherKind.BLIZZARD)>.4f;
    }
    private static boolean open(ServerLevel w,BlockPos p) {
        return !Transit.lunar(w) && w.dimensionType().hasSkyLight() &&
                w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ())<=p.getY()+2;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if(s.getValue(RINGING)) {
            w.setBlock(p,s.setValue(RINGING,false),2);
            if(!frozen(w,p) && !Transit.lunar(w))
                w.playSound(null,p,SoundEvents.STONE_BUTTON_CLICK_OFF,SoundSource.BLOCKS,.26f,1.7f);
        }
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if(!s.getValue(RINGING) && open(w,p) && !frozen(w,p))sound(w,p,s);
    }
    private void sound(ServerLevel w,BlockPos p,BlockState s) {
        w.setBlock(p,s.setValue(RINGING,true),2);
        w.playSound(null,p,SoundEvents.STONE_BUTTON_CLICK_ON,SoundSource.BLOCKS,.5f,1.45f);
        w.playSound(null,p,SoundEvents.POINTED_DRIPSTONE_HIT,SoundSource.BLOCKS,.35f,1.7f);
        w.gameEvent(null,GameEvent.BLOCK_ACTIVATE,p);
        var from=Vec3.atCenterOf(p);
        for(var mouse:w.getEntitiesOfClass(GhostMouse.class,new AABB(p).inflate(5),e->e.isAlive() &&
                !e.isNoAi() && e.distanceToSqr(from)<=25)) {
            if(w.clip(new ClipContext(from,mouse.getEyePosition(),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,mouse)).getType()==HitResult.Type.MISS)mouse.maskHearing();
        }
        w.scheduleTick(p,this,8);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if(player.isSpectator() || !w.mayInteract(player,p))return InteractionResult.FAIL;
        if(w instanceof ServerLevel server && !s.getValue(RINGING)) {
            if(frozen(server,p) || Transit.lunar(w))
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar.stone_strings.mute"),true);
            else {
                sound(server,p,s);
                Wildlife.award(player,"chips_in_the_wind");
            }
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
}
