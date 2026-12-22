package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Chapter 447: nearly 1.5 m high, taller than lineleaf grass. Close observers can still see through it. */
@EventBusSubscriber(modid="miststar")
public final class TallGrass extends DoublePlantBlock {
    static final String ID="tall_grass";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,TallGrass::new));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    TallGrass() {
        super(Properties.of().noCollission().noOcclusion().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(FACE);
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return s.getValue(HALF)==DoubleBlockHalf.UPPER?box(1,0,1,15,8,15):box(2,0,2,14,16,14);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var s=super.getStateForPlacement(ctx);
        var upper=ctx.getClickedPos().above();
        var player=ctx.getPlayer();
        if (s==null || !ctx.getLevel().getFluidState(upper).isEmpty() || !ctx.getLevel().getFluidState(ctx.getClickedPos()).isEmpty()
                || player!=null && !ctx.getLevel().mayInteract(player,upper)) return null;
        return s.setValue(FACE,ctx.getHorizontalDirection());
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack) {
        w.setBlock(p.above(),s.setValue(HALF,DoubleBlockHalf.UPPER),UPDATE_ALL);
    }
    static BlockState stem(Direction d) { return Shore.block(ID).defaultBlockState().setValue(FACE,d); }
    static boolean grow(LevelAccessor w,BlockPos p,Direction d,ServerPlayer player) {
        if (w.isOutsideBuildHeight(p) || w.isOutsideBuildHeight(p.above())) return false;
        if (player!=null) {
            if (!w.hasChunkAt(p) || !player.serverLevel().mayInteract(player,p) || !player.serverLevel().mayInteract(player,p.above())) return false;
        } else {
            if (!(w instanceof WorldGenLevel gen) || !gen.ensureCanWrite(p) || !gen.ensureCanWrite(p.above())) return false;
            var biome=w.getBiome(p);
            if (!Habitat.grassland(biome) && !biome.is(FOREST)) return false;
        }
        var s=stem(d);
        if (!w.isEmptyBlock(p) || !w.isEmptyBlock(p.above()) || !s.canSurvive(w,p)) return false;
        DoublePlantBlock.placeAt(w,s,p,UPDATE_CLIENTS);
        return true;
    }
    static boolean patch(WorldGenLevel w,BlockPos p,RandomSource random) {
        var dir=Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int n=0;
        for (int i=-3;i<=3;i++) {
            var q=p.relative(dir,i);
            for (int j=-1;j<=1;j++) {
                if (j!=0 && random.nextInt(3)==0) continue;
                var spot=q.relative(dir.getClockWise(),j);
                var d=Direction.Plane.HORIZONTAL.getRandomDirection(random);
                if (grow(w,spot,d,null) || grow(w,spot.above(),d,null) || grow(w,spot.below(),d,null)) n++;
            }
        }
        return n>0;
    }
    private static boolean intact(Level w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var a=w.getBlockState(p);
        if (!(a.getBlock() instanceof TallGrass) || a.getValue(HALF)!=DoubleBlockHalf.LOWER) return false;
        var b=w.getBlockState(p.above());
        return b.is(a.getBlock()) && b.getValue(HALF)==DoubleBlockHalf.UPPER && b.getValue(FACE)==a.getValue(FACE);
    }
    static boolean concealed(Player player) {
        if (player.isSpectator() || player.isPassenger() || player.isSprinting() || player.getBbHeight()>1.5001f
                || !player.isCrouching() && !player.isVisuallyCrawling()) return false;
        var p=player.blockPosition();
        if (!intact(player.level(),p)) return false;
        int n=0;
        for (var d:Direction.Plane.HORIZONTAL)
            if (intact(player.level(),p.relative(d)) && ++n==2) return true;
        return false;
    }
    @SubscribeEvent public static void visibility(LivingEvent.LivingVisibilityEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getLookingEntity() instanceof Mob observer)
                || !(player.level() instanceof ServerLevel w) || observer.level()!=w || observer.distanceToSqr(player)<=36
                || observer.getTarget()!=null || observer.getLastHurtByMob()==player || !PlanetEcology.nativeWorld(w)) return;
        if (concealed(player)) event.modifyVisibility(.6);
    }
    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity entity) {
        if (s.getValue(HALF)==DoubleBlockHalf.LOWER && entity instanceof ServerPlayer player
                && player.tickCount%20==0 && p.equals(player.blockPosition()) && PlanetEcology.nativeWorld(w) && concealed(player))
            Wildlife.award(player,"below_the_blades");
    }
}
