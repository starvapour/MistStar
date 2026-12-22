package cn.miststar;

import cn.miststar.weather.WeatherKind;
import cn.miststar.weather.WeatherSample;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class ThunderChime extends Block implements EntityBlock {
    static final String ID="thunderwood_inverted_chime";
    static final BooleanProperty RINGING=BlockStateProperties.POWERED;
    static final int DURATION=12;
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Chips>> TYPE=Miststar.ANCHORS.register(ID,
            ()->BlockEntityType.Builder.of(Chips::new,Shore.block(ID)).build(null));
    private static final VoxelShape DISK=Shapes.or(box(2,0,5,14,1.75,11),box(3,0,3,13,1.75,13),box(5,0,2,11,1.75,14));
    private static final VoxelShape PICK=Shapes.or(DISK,box(2.25,1.75,2.875,13,13.5,12.125));

    ThunderChime() {
        super(Properties.of().strength(.45f).sound(SoundType.WOOD).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(RINGING,false));
    }
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,ThunderChime::new));
        ThunderRation.register();
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(RINGING); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return PICK; }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return DISK; }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && !(w instanceof Level level && level.dimension()==Cocoon.KEY);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos q) {
        return d==Direction.DOWN && !canSurvive(s,w,p) ? Blocks.AIR.defaultBlockState() : super.updateShape(s,d,neighbor,w,p,q);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) {return new Chips(p,s);}
    static final class Chips extends BlockEntity {
        long visibleStart=-1;
        Chips(BlockPos p,BlockState state) {super(TYPE.get(),p,state);}
    }
    @Override protected boolean isSignalSource(BlockState s) {return true;}
    @Override protected int getSignal(BlockState s,BlockGetter w,BlockPos p,Direction side) {
        return s.getValue(RINGING)?15:0;
    }

    private static final WeatherKind[] WINDS={WeatherKind.VORTEX,WeatherKind.BLIZZARD,WeatherKind.TORNADO,
            WeatherKind.SANDSTORM,WeatherKind.OCEAN_STORM,WeatherKind.THUNDERHEAD};
    static boolean gust(WeatherSample sample) {
        for (var k:WINDS) if (sample.get(k)>0 && k.windForce.get()>0) return true;
        return false;
    }
    static boolean exposed(ServerLevel w,BlockPos p) {
        return !Transit.lunar(w) && LocalWeather.outdoors(w,p.above())
                && w.getFluidState(p.above()).isEmpty();
    }
    // 仅在区块活跃时按位置错开采样。无风或有屋顶时不改方块，也不发包。
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level w,BlockState s,BlockEntityType<T> type) {
        if (w.isClientSide || type!=TYPE.get()) return null;
        return (level,p,state,be)->{
            if ((level.getGameTime()+p.hashCode())%100!=0 || state.getValue(RINGING)) return;
            if (level instanceof ServerLevel server && exposed(server,p)
                    && gust(LocalWeather.at(server,p.above()))) ring(server,p,state);
        };
    }
    static boolean ring(ServerLevel w,BlockPos p,BlockState s) {
        if (!s.is(Shore.block(ID)) || s.getValue(RINGING) || w.getBlockState(p)!=s || !s.canSurvive(w,p)) return false;
        if (!w.setBlockAndUpdate(p,s.setValue(RINGING,true))) return false;
        w.scheduleTick(p,s.getBlock(),DURATION);
        if (!w.dimension().equals(Transit.MOONS.get("to_ice"))) {
            w.playSound(null,p,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.5f,1.15f+w.random.nextFloat()*.3f);
            w.gameEvent((net.minecraft.world.entity.Entity)null,GameEvent.BLOCK_ACTIVATE,p);
        }
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (s.getValue(RINGING)) w.setBlockAndUpdate(p,s.setValue(RINGING,false));
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (player.isSpectator() || !w.mayInteract(player,p)) return InteractionResult.FAIL;
        if (w instanceof ServerLevel level && ring(level,p,s)) Wildlife.award(player,"wind_from_below");
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
}
