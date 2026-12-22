package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.*;

final class CurtainAnemone extends Block {
    static final String ID="curtain_anemone", FROND=ID+"_frond";
    static final BooleanProperty LIT=BlockStateProperties.LIT, LEAN=BooleanProperty.create("lean"), OPEN=BlockStateProperties.OPEN;
    static final ResourceLocation GLADE=ResourceLocation.parse("miststar:indigo_glade"), FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final VoxelShape VEIL=box(3,.8,4.5,13,16,12);
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,CurtainAnemone::new));
        Wildlife.item(FROND,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    CurtainAnemone() {
        super(Properties.of().sound(SoundType.SLIME_BLOCK).strength(.2f).noCollission().noOcclusion().lightLevel(s->s.getValue(LIT)?5:0));
        registerDefaultState(defaultBlockState().setValue(LIT,false).setValue(LEAN,false).setValue(OPEN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(LIT,LEAN,OPEN); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return VEIL; }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var q=p.above();
        var log=w.getBlockState(q);
        return log.is(BlockTags.LOGS) && log.isFaceSturdy(w,q,Direction.DOWN);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==Direction.UP && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static boolean dark(long time) {
        long t=Math.floorMod(time,24000L);
        return t>=13000 && t<23000;
    }
    static BlockState curtain(boolean lit) { return Shore.block(ID).defaultBlockState().setValue(LIT,lit); }
    @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving) {
        if (!w.isClientSide && !old.is(this)) w.scheduleTick(p,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!s.canSurvive(w,p)) { w.destroyBlock(p,true); return; }
        boolean sway=!s.getValue(LEAN) && (r.nextInt(4)==0 || LocalWeather.at(w,p).get(WeatherKind.THUNDERHEAD)>0);
        var next=s.setValue(LIT,dark(w.getDayTime())).setValue(LEAN,sway).setValue(OPEN,false);
        if (s!=next) w.setBlock(p,next,UPDATE_ALL);
        w.scheduleTick(p,this,70+r.nextInt(31));
    }
    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (!(w instanceof ServerLevel server) || !(e instanceof LivingEntity victim) || !victim.isAlive()
                || victim instanceof LuminousThreadworm || victim.isSpectator() || victim instanceof Player player && player.isCreative()
                || s.getValue(OPEN) || !VEIL.bounds().move(p).intersects(victim.getBoundingBox())
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        if (LuminousThreadworm.release(server,p,victim)) w.setBlock(p,s.setValue(OPEN,true),UPDATE_CLIENTS);
    }
    static boolean patch(WorldGenLevel w,BlockPos top) {
        // Sample open water first. Search only the nearby overhangs, never carve the shore.
        var shore=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,top).below();
        if (!w.getFluidState(shore).is(FluidTags.WATER)) return false;
        int count=0;
        var state=curtain(false);
        for (var d:Direction.Plane.HORIZONTAL) for (int i=1;i<=5;i++) {
            var foot=shore.relative(d,i);
            for (int y=2;y<=10;y++) {
                var pos=foot.above(y);
                if (!w.ensureCanWrite(pos) || w.isOutsideBuildHeight(pos.above())) break;
                if (!state.canSurvive(w,pos) || !w.isEmptyBlock(pos) || !w.isEmptyBlock(pos.below())) continue;
                var biome=w.getBiome(pos);
                if (!biome.is(FOREST) && !biome.is(GLADE)) continue;
                if (w.setBlock(pos,state,UPDATE_CLIENTS)) {
                    w.scheduleTick(pos,state.getBlock(),20+count*13);
                    if (++count==4) return true;
                }
            }
        }
        return count>0;
    }
}
