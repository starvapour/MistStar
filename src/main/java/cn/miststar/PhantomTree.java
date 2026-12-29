package cn.miststar;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.STAGE;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

final class PhantomTree extends TreePart {
    private static final String PREFIX="starphantom_tree_";
    private final String part;

    private PhantomTree(String part) {
        super(properties(part));
        this.part=part;
        registerDefaultState(defaultBlockState().setValue(LIT,false));
    }
    private static Properties properties(String part) {
        return Properties.ofFullCopy(Blocks.OAK_PLANKS).randomTicks();
    }
    static boolean item(String id) {
        return List.of("root","log","leaves","planks").contains(id.substring(PREFIX.length()));
    }
    private static final class SilverLeaves extends LeavesBlock {
        SilverLeaves() {
            super(Properties.ofFullCopy(Blocks.OAK_LEAVES));
            registerDefaultState(defaultBlockState().setValue(LIT,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(LIT);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            super.tick(s,w,p,r);
            var actual=w.getBlockState(p);
            if (actual.is(this) && actual.getValue(LIT)!=w.isNight()) w.setBlock(p,actual.setValue(LIT,w.isNight()),2);
            if (actual.getValue(PERSISTENT)) w.scheduleTick(p,this,100);
        }
        @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving) {
            super.onPlace(s,w,p,old,moving);
            if (!w.isClientSide && !old.is(this) && s.getValue(PERSISTENT)) w.scheduleTick(p,this,20);
        }
    }
    static final String SEEDLING="starphantom_seedling";

    private static final class Seedling extends BushBlock implements BonemealableBlock {
        Seedling() {
            super(Properties.ofFullCopy(Blocks.OAK_SAPLING).lightLevel(s->s.getValue(LIT)?4:0));
            registerDefaultState(defaultBlockState().setValue(STAGE,0).setValue(LIT,false));
        }
        @Override protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            b.add(STAGE,LIT);
        }
        @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) { return s.is(BlockTags.DIRT); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return box(2,0,2,14,8,14);
        }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return true; }
        @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
        @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
            if (s.getValue(STAGE)==0) {
                w.setBlock(p,s.setValue(STAGE,1).setValue(LIT,w.isNight()),2);
                w.scheduleTick(p,this,100);
            } else if (PhantomTree.grow(w,p,false)) NativeMeadow.treeGrown(w,p,r);
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (w.getMaxLocalRawBrightness(p.above())>=9 && r.nextInt(7)==0) performBonemeal(w,r,p,s);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (s.getValue(STAGE)!=1) return;
            if (s.getValue(LIT)!=w.isNight()) w.setBlock(p,s.setValue(LIT,w.isNight()),2);
            w.scheduleTick(p,this,100);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (!s.getValue(LIT) || !w.isNight()) return InteractionResult.PASS;
            if (w instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.END_ROD,p.getX()+.5,p.getY()+.43,p.getZ()+.5,6,.16,.04,.16,.012);
                Wildlife.award(player,"first_starlight");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    static void register() {
        Shore.parts.put(SEEDLING,Miststar.BLOCKS.register(SEEDLING,Seedling::new));
        Shore.parts.put(PREFIX+"log",Miststar.BLOCKS.register(PREFIX+"log",()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(PREFIX+"leaves",Miststar.BLOCKS.register(PREFIX+"leaves",SilverLeaves::new));
        Shore.parts.put(PREFIX+"planks",Miststar.BLOCKS.register(PREFIX+"planks",()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        for (String part:List.of("root","whorl"))
            Shore.parts.put(PREFIX+part,Miststar.BLOCKS.register(PREFIX+part,()->new PhantomTree(part)));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(HORIZONTAL_FACING,LIT);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return part.equals("root")?box(3,0,3,13,16,13):Shapes.block();
    }
    private static BlockState state(String id,Direction d) {
        return Shore.block(PREFIX+id).defaultBlockState().setValue(HORIZONTAL_FACING,d);
    }
    static void structure(BlockPos base,BiConsumer<BlockPos,BlockState> put) {
        var tree=new Crown("starphantom_tree");
        tree.trunk(base,7);
        var center=base.above(5);
        tree.special(center,state("whorl",Direction.EAST));
        tree.disc(center,2,1);
        tree.disc(center.above(),2,1);
        tree.disc(center.above(2),1,1);
        for (var d:Direction.Plane.HORIZONTAL) {
            tree.foliage(center.relative(d,3));
            tree.foliage(center.relative(d,2).below());
        }
        tree.send(put);
    }
    static boolean wild(LevelAccessor w,BlockPos base,RandomSource random) {
        if (!grow(w,base,true)) return false;
        boolean scarce=w.getBiome(base).is(net.minecraft.resources.ResourceLocation.parse("miststar:xiankong_mountain"));
        if (random.nextInt(scarce?24:3)==0) {
            var p=base.relative(Direction.Plane.HORIZONTAL.getRandomDirection(random),3);
            var seed=Shore.block(SEEDLING).defaultBlockState();
            if (w.isEmptyBlock(p) && seed.canSurvive(w,p)) w.setBlock(p,seed,2);
        }
        return true;
    }

    static boolean grow(LevelAccessor w,BlockPos base,boolean natural) {
        if (!w.getBlockState(base.below()).is(BlockTags.DIRT)) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,plan::put);
        for (var p:plan.keySet()) {
            if (!natural && p.equals(base)) continue;
            if (w.isOutsideBuildHeight(p) || !w.isEmptyBlock(p) && !w.getBlockState(p).is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        }
        plan.forEach((p,s)->w.setBlock(p,s,2));
        w.scheduleTick(base.above(5),Shore.block(PREFIX+"whorl"),20);
        return true;
    }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (part.equals("root") && w.isEmptyBlock(p.above()) && r.nextInt(4)==0) grow(w,p,false);
        if (part.equals("whorl") && !w.getBlockTicks().hasScheduledTick(p,this)) tick(s,w,p,r);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (!part.equals("whorl")) return;
        boolean night=w.isNight();
        if (night!=s.getValue(LIT)) {
            structure(p.below(5),(pos,expected)-> {
                var actual=w.getBlockState(pos);
                if (actual.hasProperty(LIT) && actual.is(expected.getBlock()))
                    w.setBlock(pos,actual.setValue(LIT,night),2);
            });
        }
        HaloDrift.beckon(w,p);
        if (random.nextInt(24)==0) Thornfruit.ripen(w,p);
        if (Drifter.moonlit(w,p) && random.nextInt(6)==0 && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && w.getNearestPlayer(p.getX(),p.getY(),p.getZ(),48,false)!=null
                && w.getEntitiesOfClass(Drifter.class,new net.minecraft.world.phys.AABB(p).inflate(10),Drifter::butterfly).isEmpty()) {
            for (var d:Direction.Plane.HORIZONTAL) {
                var point=p.relative(d,2).below(2);
                if (!w.isEmptyBlock(point)) continue;
                var moth=Wildlife.BUTTERFLY.get().create(w);
                moth.moveTo(point.getX()+.5,point.getY()+.25,point.getZ()+.5,0,0);
                moth.home(p);
                w.addFreshEntity(moth);
            }
        }
        w.scheduleTick(p,this,100);
    }
}
