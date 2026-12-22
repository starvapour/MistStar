package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.shapes.*;

import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class Starplate extends Block implements SimpleWaterloggedBlock {
    static final String ID="starplate_plant", SHARD="starplate_shell_shard", VALLEY="tianming_valley";
    static final DirectionProperty FACE=BlockStateProperties.FACING;
    static final BooleanProperty WET=BlockStateProperties.WATERLOGGED;
    static final IntegerProperty SKY=IntegerProperty.create("sky",0,3);
    private static final VoxelShape[] SHEETS={
        box(1,14,1,15,16,15),box(1,0,1,15,2,15),
        box(1,1,14,15,15,16),box(1,1,0,15,15,2),
        box(14,1,1,16,15,15),box(0,1,1,2,15,15)
    };
    Starplate() {
        super(Properties.of().strength(.9f).sound(SoundType.AMETHYST).randomTicks().noOcclusion()
                .lightLevel(s->8));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.UP).setValue(WET,false).setValue(SKY,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,WET,SKY); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return SHEETS[s.getValue(FACE).get3DDataValue()];
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        Direction face=s.getValue(FACE);
        var base=p.relative(face.getOpposite());
        return w.getBlockState(base).isFaceSturdy(w,base,face);
    }
    static BlockState leaf(LevelAccessor w,BlockPos p,Direction face,int sky) {
        var fluid=w.getFluidState(p);
        if (!w.isEmptyBlock(p) && !(w.getBlockState(p).is(Blocks.WATER) && fluid.isSource())) return null;
        var s=Shore.block(ID).defaultBlockState().setValue(FACE,face).setValue(WET,!fluid.isEmpty()).setValue(SKY,sky);
        return s.canSurvive(w,p)?s:null;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return leaf(c.getLevel(),c.getClickedPos(),c.getClickedFace(),2);
    }
    @Override protected FluidState getFluidState(BlockState s) {
        return s.getValue(WET)?Fluids.WATER.getSource(false):super.getFluidState(s);
    }
    @Override protected BlockState updateShape(BlockState s,Direction dir,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (s.getValue(WET)) w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return dir==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static boolean onStar(Level w) { return w.dimension()==Transit.STAR || Transit.home(w); }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        long time=Math.floorMod(w.getDayTime(),24000);
        if (time<13000 || time>=23000 || !onStar(w) || LocalWeather.wet(w,p) || !w.canSeeSkyFromBelowWater(p)) return;
        // 天光更新可能比盖顶晚一刻，额外检查即时高度图。
        if (!s.getValue(WET) && w.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                p.getX(),p.getZ())>p.getY()+1) return;
        int sky=time<16500?1:time<19500?2:3;
        if (sky!=s.getValue(SKY)) w.setBlock(p,s.setValue(SKY,sky),2);
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        if (s.getValue(SKY)==0 || s.getValue(WET) || r.nextInt(28)!=0) return;
        var face=s.getValue(FACE);
        var spot=p.getCenter().relative(face,-.3);
        w.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                spot.x,spot.y,spot.z,face.getStepX()*.005,.006,face.getStepZ()*.005);
    }
    // 薄叶低于原版落地采样偏移，fallOn 可能发给脚下岩石。只在玩家真实落地时检查脚所在格。
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void landing(LivingFallEvent event) {
        if (event.getDistance()<3 || !(event.getEntity() instanceof Player player)
                || player.level().isClientSide || !player.isAlive() || player.isSpectator() || player.isCreative()
                || !player.mayBuild() || player.isShiftKeyDown()) return;
        var w=player.level();
        var p=player.blockPosition();
        var s=w.getBlockState(p);
        if (s.is(Shore.block(ID)) && s.getValue(FACE)==Direction.UP && w.mayInteract(player,p))
            w.destroyBlock(p,true,player);
    }
    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (!w.isClientSide && s.getValue(SKY)>0 && s.getValue(FACE)==Direction.UP && e instanceof Player player
                && player.onGround() && player.blockPosition().equals(p) && player.tickCount%10==0 && w.isDay() && onStar(w))
            Wildlife.award(player,"walk_the_stars");
    }
}
