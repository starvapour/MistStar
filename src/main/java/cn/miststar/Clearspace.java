package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class Clearspace {
    static final String ID="clearspace_tree",LOG=ID+"_log",LEAVES=ID+"_leaves",SEED=ID+"_sapling",BOARD=ID+"_planks";
    private static final DirectionProperty TIP=DirectionProperty.create("tip",Direction.UP,Direction.DOWN);
    private static final BooleanProperty PLACED=BlockStateProperties.PERSISTENT;
    private record Cell(int x,int y,int z,char kind) {}
    // assembly/clearspace_tree.json v0.1.1, quarter turns are applied before placement.
    private static final Cell[][] FORMS={
        { // crook
            new Cell(0,0,0,'y'), new Cell(0,1,0,'y'), new Cell(-1,2,0,'d'), new Cell(0,2,0,'y'),
            new Cell(0,3,-2,'d'), new Cell(-2,3,0,'x'), new Cell(-1,3,0,'x'), new Cell(0,3,0,'y'),
            new Cell(0,4,-2,'z'), new Cell(0,4,-1,'z'), new Cell(-2,4,0,'y'), new Cell(0,4,0,'y'),
            new Cell(2,4,0,'d'), new Cell(0,5,-2,'u'), new Cell(-2,5,0,'u'), new Cell(0,5,0,'y'),
            new Cell(1,5,0,'x'), new Cell(2,5,0,'x'), new Cell(0,6,0,'y'), new Cell(2,6,0,'u'),
            new Cell(0,6,1,'z'), new Cell(0,6,2,'z'), new Cell(0,7,0,'u'), new Cell(0,7,2,'u')
        },
        { // steps
            new Cell(0,0,0,'y'), new Cell(0,1,0,'y'), new Cell(0,2,0,'y'), new Cell(0,2,2,'d'),
            new Cell(0,3,-1,'d'), new Cell(0,3,0,'y'), new Cell(0,3,1,'z'), new Cell(0,3,2,'z'),
            new Cell(1,3,2,'x'), new Cell(0,4,-2,'z'), new Cell(0,4,-1,'z'), new Cell(0,4,0,'y'),
            new Cell(1,4,2,'u'), new Cell(-1,5,-2,'x'), new Cell(0,5,-2,'y'), new Cell(0,5,0,'y'),
            new Cell(2,5,0,'d'), new Cell(-1,6,-2,'u'), new Cell(-2,6,0,'d'), new Cell(0,6,0,'y'),
            new Cell(1,6,0,'x'), new Cell(2,6,0,'x'), new Cell(3,6,0,'d'), new Cell(-2,7,0,'x'),
            new Cell(-1,7,0,'x'), new Cell(0,7,0,'y'), new Cell(2,7,0,'y'), new Cell(3,7,0,'x'),
            new Cell(-2,8,0,'u'), new Cell(0,8,0,'y'), new Cell(3,8,0,'u'), new Cell(0,8,1,'z'),
            new Cell(0,8,2,'z'), new Cell(0,9,0,'u'), new Cell(0,9,2,'u')
        },
        { // spire
            new Cell(0,0,0,'y'), new Cell(0,1,0,'y'), new Cell(0,2,0,'y'), new Cell(0,3,0,'y'),
            new Cell(2,3,0,'d'), new Cell(0,4,-1,'d'), new Cell(0,4,0,'y'), new Cell(1,4,0,'x'),
            new Cell(2,4,0,'x'), new Cell(0,5,-2,'z'), new Cell(0,5,-1,'z'), new Cell(-2,5,0,'d'),
            new Cell(0,5,0,'y'), new Cell(2,5,0,'y'), new Cell(0,6,-2,'u'), new Cell(-3,6,0,'x'),
            new Cell(-2,6,0,'x'), new Cell(-1,6,0,'x'), new Cell(0,6,0,'y'), new Cell(2,6,0,'u'),
            new Cell(-3,7,0,'y'), new Cell(0,7,0,'y'), new Cell(0,7,1,'d'), new Cell(2,8,-1,'d'),
            new Cell(-3,8,0,'u'), new Cell(0,8,0,'y'), new Cell(0,8,1,'z'), new Cell(0,8,2,'z'),
            new Cell(2,9,-1,'z'), new Cell(0,9,0,'y'), new Cell(1,9,0,'x'), new Cell(2,9,0,'x'),
            new Cell(0,9,2,'y'), new Cell(-1,10,-1,'z'), new Cell(2,10,-1,'u'), new Cell(-1,10,0,'x'),
            new Cell(0,10,0,'y'), new Cell(0,10,2,'u'), new Cell(-1,11,-1,'u'), new Cell(0,11,0,'u')
        },
        // 幼树组合 0.1.0，按三格和四格净高排列
        {
            new Cell(0,0,0,'y'), new Cell(0,1,0,'y'), new Cell(1,1,0,'x'),
            new Cell(0,2,0,'u'), new Cell(1,2,0,'u')
        },
        {
            new Cell(0,0,0,'y'), new Cell(0,1,0,'y'), new Cell(1,1,0,'d'),
            new Cell(0,2,-1,'z'), new Cell(0,2,0,'y'), new Cell(1,2,0,'x'),
            new Cell(0,3,-1,'u'), new Cell(0,3,0,'u'), new Cell(1,3,0,'u')
        }
    };

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,Sac::new));
        Shore.parts.put(SEED,Miststar.BLOCKS.register(SEED,Seedling::new));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    static void structure(BlockPos base,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var log=Shore.block(LOG).defaultBlockState();
        var leaf=Shore.block(LEAVES).defaultBlockState();
        var rotation=Rotation.values()[turns];
        for (var cell:FORMS[form]) {
            var pos=base.offset(new BlockPos(cell.x,cell.y,cell.z).rotate(rotation));
            var state=switch(cell.kind) {
                case 'd','u' -> leaf.setValue(TIP,cell.kind=='d'?Direction.DOWN:Direction.UP);
                case 'x','z' -> log.setValue(RotatedPillarBlock.AXIS,cell.kind=='x'?Direction.Axis.X:Direction.Axis.Z).rotate(rotation);
                default -> log;
            };
            put.accept(pos,state);
        }
    }
    static boolean wild(WorldGenLevel w,BlockPos origin,RandomSource random) {
        // Each chunk contributes one point in its central eight by eight area.
        var p=new ChunkPos(origin).getBlockAt(4+((origin.getX()&15)>>1),0,4+((origin.getZ()&15)>>1));
        var base=w.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,p);
        return grow(w,base,random,true);
    }
    static int plantedForm(LevelReader w,BlockPos p,RandomSource random) {
        for (int height=3;height<=4;height++) {
            var cap=p.above(height);
            if (w.getBlockState(cap).isFaceSturdy(w,cap,Direction.DOWN)) return height;
        }
        return random.nextInt(3);
    }

    static boolean grow(ServerLevelAccessor w,BlockPos p,RandomSource random,boolean wild) {
        if (!w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        if (wild && (!w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) || !w.isEmptyBlock(p))) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        int form=wild?random.nextInt(3):plantedForm(w,p,random);
        int start=random.nextInt(4);
        for (int i=0;i<(form>=3?4:1);i++) {
            plan.clear();
            structure(p,form,(start+i)%4,plan::put);
            if (!fits(w,p,plan.keySet())) continue;
            plan.forEach((q,s)->w.setBlock(q,s,2));
            if (wild && w.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
                populate(w,plan,1+random.nextInt(2));
            return true;
        }
        return false;
    }

    private static boolean fits(ServerLevelAccessor w,BlockPos p,Set<BlockPos> cells) {
        for (var q:cells) {
            if (w.isOutsideBuildHeight(q) || !w.hasChunkAt(q) || (w instanceof WorldGenLevel gen && !gen.ensureCanWrite(q))) return false;
            var old=w.getBlockState(q);
            if (!old.isAir() && !(q.equals(p) && old.is(Shore.block(SEED)))
                    && (!old.is(BlockTags.REPLACEABLE_BY_TREES) || old.is(Shore.block(LEAVES)))) return false;
        }
        return true;
    }
    // Store the occupants with the same chunk as their branches, only during initial terrain generation.
    static int populate(ServerLevelAccessor w,Map<BlockPos,BlockState> plan,int limit) {
        int added=0;
        for (var entry:plan.entrySet()) {
            var state=entry.getValue();
            if (!state.is(Shore.block(LOG)) || state.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Y) continue;
            if (BounceMimic.nest(w,entry.getKey()) && ++added>=limit) break;
        }
        return added;
    }
    static boolean sheltered(ServerLevel level,BlockPos pos) {
        var leaf=Shore.block(LEAVES);
        var log=Shore.block(LOG);
        var cursor=new BlockPos.MutableBlockPos();
        for (int cx=(pos.getX()-6)>>4;cx<=((pos.getX()+6)>>4);cx++)
            for (int cz=(pos.getZ()-6)>>4;cz<=((pos.getZ()+6)>>4);cz++) {
                var chunk=level.getChunkSource().getChunkNow(cx,cz);
                if (chunk==null) continue;
                for (int sy=(pos.getY()-6)>>4;sy<=((pos.getY()+6)>>4);sy++) {
                    if (level.isOutsideBuildHeight(sy<<4)) continue;
                    var section=chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (!section.maybeHas(state->state.is(leaf))) continue;
                    for (int x=Math.max(cx<<4,pos.getX()-6);x<=Math.min((cx<<4)+15,pos.getX()+6);x++)
                        for (int z=Math.max(cz<<4,pos.getZ()-6);z<=Math.min((cz<<4)+15,pos.getZ()+6);z++) {
                            int dx=x-pos.getX(),dz=z-pos.getZ(),r=36-dx*dx-dz*dz;
                            if (r<0) continue;
                            int height=(int)Math.sqrt(r);
                            for (int y=Math.max(sy<<4,pos.getY()-height);y<=Math.min((sy<<4)+15,pos.getY()+height);y++) {
                                var s=section.getBlockState(x&15,y&15,z&15);
                                if (s.is(leaf) && chunk.getBlockState(cursor.set(x,y-s.getValue(TIP).getStepY(),z)).is(log)) return true;
                            }
                        }
                }
            }
        return false;
    }
    private static final class Sac extends Block {
        private static final VoxelShape UP=box(3,0,3,13,15,13),DOWN=box(3,1,3,13,16,13);
        Sac() {
            super(Properties.of().strength(.2f).sound(SoundType.GRASS).noOcclusion());
            registerDefaultState(defaultBlockState().setValue(TIP,Direction.UP).setValue(PLACED,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(TIP,PLACED); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(PLACED,true).setValue(TIP,context.getClickedFace()==Direction.DOWN?Direction.DOWN:Direction.UP);
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return s.getValue(TIP)==Direction.UP?UP:DOWN;
        }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
            if (!s.getValue(PLACED) && side==s.getValue(TIP).getOpposite() && !other.is(Shore.block(LOG)))
                return Blocks.AIR.defaultBlockState();
            return s;
        }
    }
    private static final class Seedling extends BushBlock implements BonemealableBlock {
        Seedling() { super(Properties.ofFullCopy(Blocks.OAK_SAPLING)); }
        @Override protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) {
            return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                    || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BLACKSTONE);
        }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return true; }
        @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
        @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
            if (grow(w,p,r,false)) NativeMeadow.treeGrown(w,p,r);
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (r.nextInt(14)==0 && (w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) || w.getMaxLocalRawBrightness(p.above())>=9))
                performBonemeal(w,r,p,s);
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
            return box(3,0,3,13,14,13);
        }
    }
}
