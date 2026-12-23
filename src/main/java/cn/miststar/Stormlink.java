package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.shapes.*;

final class Stormlink extends Block {
    static final String ID="stormlink_vine", SAMPLE=ID+"_segment_sample";
    static final IntegerProperty PART=IntegerProperty.create("part",0,2);
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty ATTACHED=BlockStateProperties.ATTACHED;
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:xiankong_mountain");

    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,Stormlink::new));
        Wildlife.item(SAMPLE,Cutting::new);
        Miststar.FEATURES.register(ID,GroveFeature::new);
    }

    Stormlink() {
        super(Properties.of().strength(.65f).sound(SoundType.GRASS).noCollission().noOcclusion().randomTicks());
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.EAST).setValue(PART,0).setValue(ATTACHED,true));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART,FACE,ATTACHED); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return s.setValue(FACE,m.mirror(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        double y=s.getValue(PART)==1?3.5:6;
        return s.getValue(FACE).getAxis()==Direction.Axis.X ? box(0,y,2,16,14.5,14) : box(2,y,0,14,14.5,16);
    }

    static BlockState piece(int part,Direction d,boolean attached) {
        return Shore.block(ID).defaultBlockState().setValue(FACE,d).setValue(PART,part).setValue(ATTACHED,attached);
    }

    static void preview(BiConsumer<BlockPos,BlockState> put) {
        for (int i=0;i<3;i++) put.accept(new BlockPos(i-1,0,0),piece(i,Direction.EAST,false));
    }

    private static boolean matches(BlockState adjacent,int part,Direction d) {
        return part<0 || part>2 ? adjacent.is(Shore.block(Thunderwood.LOG)) : adjacent==piece(part,d,true);
    }

    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState adjacent,LevelAccessor w,BlockPos p,BlockPos n) {
        var d=s.getValue(FACE);
        if (side.getAxis()!=d.getAxis()) return s;
        return matches(adjacent,s.getValue(PART)+(side==d?1:-1),d)?s:Blocks.AIR.defaultBlockState();
    }

    static boolean intact(LevelReader w,BlockPos middle,Direction d) {
        for (int i=-2;i<=2;i++) {
            var q=middle.relative(d,i);
            if (!w.hasChunkAt(q) || !matches(w.getBlockState(q),i+1,d)) return false;
        }
        return true;
    }

    @Override public boolean isRandomlyTicking(BlockState s) { return s.getValue(PART)==1 && s.getValue(ATTACHED); }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        var d=s.getValue(FACE);
        if (!w.getBiome(p).is(HOME) || !w.canSeeSky(p.above()) || !intact(w,p,d)) return;
        var weather=LocalWeather.at(w,p.above());
        if (!weather.thunder()) return;
        LacquerBorer.pulse(w,p.relative(d,2),weather);
        LacquerBorer.pulse(w,p.relative(d,-2),weather);
        for (int i=-6;i<=6;i++) {
            double f=i*.25;
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.getX()+.5+d.getStepX()*f,
                    p.getY()+.44+.12*Math.abs(f),p.getZ()+.5+d.getStepZ()*f,2,.04,.035,.04,.008);
        }
    }

    static boolean allowed(LevelReader w,BlockPos q,Player player) {
        if (w.isOutsideBuildHeight(q) || !w.hasChunkAt(q)) return false;
        if (player!=null) return player.mayBuild() && !player.isSpectator() && player.level().mayInteract(player,q)
                && player.level().getWorldBorder().isWithinBounds(q);
        // ensureCanWrite logs an error on an outlying branch even during a dry run.
        if (w instanceof WorldGenRegion region && region.getCenter().getChessboardDistance(new ChunkPos(q))
                > ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES).blockStateWriteRadius()) return false;
        return !(w instanceof WorldGenLevel gen) || gen.ensureCanWrite(q);
    }

    static boolean join(Level w,BlockPos log,Direction d,Player player) {
        if (!d.getAxis().isHorizontal()) return false;
        for (int i=0;i<=4;i++) {
            var q=log.relative(d,i);
            if (!allowed(w,q,player)) return false;
            if (i==0 || i==4) {
                if (!w.getBlockState(q).is(Shore.block(Thunderwood.LOG))) return false;
            } else if (!w.isEmptyBlock(q)) return false;
        }
        if (!w.isClientSide)
            for (int i=0;i<3;i++) w.setBlock(log.relative(d,i+1),piece(i,d,true),UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE);
        return true;
    }

    private static final class Cutting extends Item {
        Cutting() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var w=ctx.getLevel();
            var player=ctx.getPlayer();
            if (player==null || !join(w,ctx.getClickedPos(),ctx.getClickedFace(),player)) return InteractionResult.PASS;
            if (!w.isClientSide) {
                ctx.getItemInHand().consume(1,player);
                if (!player.isCreative()) Wildlife.award(player,"reconnected");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    private static BlockPos offset(BlockPos p,Rotation rot,int x,int y,int z) {
        return p.offset(new BlockPos(x,y,z).rotate(rot));
    }

    // 双株和三株均沿绑定包的宿主原点和树冠方向放置
    static void structure(BlockPos base,Rotation rot,boolean trio,BiConsumer<BlockPos,BlockState> put) {
        Thunderwood.structure(base,2,(rot.ordinal()+1)%4,put);
        Thunderwood.structure(offset(base,rot,9,0,5),0,rot.ordinal(),put);
        if (trio) Thunderwood.structure(offset(base,rot,20,0,6),1,(rot.ordinal()+2)%4,put);
        var d=rot.rotate(Direction.EAST);
        for (int i=0;i<3;i++) {
            put.accept(offset(base,rot,3+i,5,4),piece(i,d,true));
            if (trio) put.accept(offset(base,rot,14+i,5,7),piece(i,d,true));
        }
    }

    static boolean grow(WorldGenLevel w,BlockPos base,Rotation rot,boolean trio,ServerPlayer player) {
        var hubs=new ArrayList<BlockPos>();
        hubs.add(base);
        hubs.add(offset(base,rot,9,0,5));
        if (trio) hubs.add(offset(base,rot,20,0,6));
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        for (var root:hubs) {
            if (!allowed(w,root,player) || !w.isEmptyBlock(root)) return false;
            if (player==null && !Grove.biomeAt(w,root).is(HOME)) return false;
            var bed=root.below();
            // 山巅落差至多补两格竖直根，羽毛保持原布局
            while (player==null && root.getY()-bed.getY()<=2 && w.isEmptyBlock(bed)) {
                plan.put(bed,Shore.block(Thunderwood.LOG).defaultBlockState());
                bed=bed.below();
            }
            var ground=w.getBlockState(bed);
            if (!ground.isFaceSturdy(w,bed,Direction.UP)) return false;
            if (player==null && !ground.is(BlockTags.DIRT) && !ground.is(BlockTags.BASE_STONE_OVERWORLD) && !ground.is(Blocks.CALCITE)) return false;
        }
        structure(base,rot,trio,plan::put);
        var lateral=new HashMap<BlockPos,BlockState>();
        var cells=plan.entrySet().iterator();
        while (cells.hasNext()) {
            var cell=cells.next();
            var q=cell.getKey();
            if (!allowed(w,q,player)) return false;
            if (player==null && cell.getValue().is(Shore.block(ID)) && !Grove.biomeAt(w,q).is(HOME)) return false;
            var old=w.getBlockState(q);
            boolean clear=old.isAir() || player==null && old.is(BlockTags.REPLACEABLE_BY_TREES) && !old.is(BlockTags.LEAVES);
            if (q.getY()==base.getY() && !hubs.contains(q)) {
                if (clear && w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP)) lateral.put(q,cell.getValue());
                cells.remove();
            } else if (!clear) return false;

        }
        // 沿用雷芒树的坡面规则，只保留实接主干的横根
        var queue=new ArrayDeque<>(hubs);
        while (!queue.isEmpty()) {
            var p=queue.remove();
            for (var d:Direction.Plane.HORIZONTAL) {
                var q=p.relative(d);
                var s=lateral.remove(q);
                if (s!=null) {
                    plan.put(q,s);
                    queue.add(q);
                }
            }
        }
        if (player!=null) for (var cell:plan.entrySet())
            if (!player.level().isUnobstructed(cell.getValue(),cell.getKey(),CollisionContext.empty())) return false;
        plan.forEach((q,s)->w.setBlock(q,s,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE));
        return true;
    }

    static boolean admin(ServerPlayer player,BlockPos base) {
        var rot=Rotation.values()[Math.floorMod(player.getDirection().get2DDataValue()-Direction.EAST.get2DDataValue(),4)];
        return grow(player.serverLevel(),base,rot,player.isShiftKeyDown(),player);
    }

    static final class GroveFeature extends Feature<NoneFeatureConfiguration> {
        GroveFeature() { super(NoneFeatureConfiguration.CODEC); }
        @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
            var w=c.level();
            var p=c.origin();
            if (p.getY()<=w.getSeaLevel()+8) return false;
            int first=c.random().nextInt(4);
            boolean trio=c.random().nextInt(4)==0;
            for (int i=0;i<4;i++) {
                var rot=Rotation.values()[(first+i)%4];
                if ((trio && grow(w,p,rot,true,null)) || grow(w,p,rot,false,null)) return true;
            }
            return false;
        }
    }
}
