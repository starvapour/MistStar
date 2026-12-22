package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.*;

final class InvertedRoot {
    static final String ID="inverted_root_tree", SAMPLE=ID+"_wood_sample", WOOD=ID+"_heartwood",
            BOARD=ID+"_planks", GRIP=ID+"_grip", STAIRS=ID+"_stairs", RIM=ID+"_rim",
            SHAFT=ID+"_upright", SLANT=ID+"_slant", ELBOW=ID+"_elbow", RUN=ID+"_run";
    static final String GALLERY="mature_inverted_root_gallery";
    record Section(int[] pos,String block) {}
    record Assembly(Map<String,List<Section>> templates) {}
    static List<Section> layout(String id,String template) {
        String path="/assets/miststar/assembly/"+id+".json";
        try (var in=InvertedRoot.class.getResourceAsStream(path);
             var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader,Assembly.class).templates.get(template);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    static final List<Section> SECTIONS=layout(GALLERY,"gallery");
    private static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;

    static void register() {
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        for (var id:List.of(RIM,SHAFT,SLANT,ELBOW,RUN))
            Shore.parts.put(id,Miststar.BLOCKS.register(id,()->id.equals(ELBOW) || id.equals(RUN)?new Bend(id):new Tube(id)));
        for (String id:SECTIONS.stream().map(s->s.block.substring(9)).distinct().toList())
            Shore.parts.put(id,Miststar.BLOCKS.register(id,()->new Bend(id)));
        for (var id:List.of(WOOD,BOARD))
            Shore.parts.put(id,Miststar.BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Shore.parts.put(STAIRS,Miststar.BLOCKS.register(STAIRS,()->new StairBlock(Shore.block(BOARD).defaultBlockState(),
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_STAIRS))));
        Shore.parts.put(GRIP,Miststar.BLOCKS.register(GRIP,()->new LadderBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.LADDER)) {}));
        for (var id:List.of(WOOD,BOARD,STAIRS,GRIP))
            Wildlife.item(id,()->new BlockItem(Shore.block(id),new Item.Properties()));
        Wildlife.item(SAMPLE,()->new Item(new Item.Properties()));
    }

    private record Piece(int[] from,int[] to) {}
    private record Model(Piece[] elements) {}

    private static class Tube extends Block {
        final VoxelShape[] shapes;
        Tube(String id) {
            super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().forceSolidOff());
            String path="/assets/miststar/models/block/"+id+".json";
            try (var in=Tube.class.getResourceAsStream(path);
                 var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
                var elements=new Gson().fromJson(reader,Model.class).elements;
                var boxes=new int[elements.length][6];
                for (int i=0;i<elements.length;i++) {
                    System.arraycopy(elements[i].from,0,boxes[i],0,3);
                    System.arraycopy(elements[i].to,0,boxes[i],3,3);
                }
                shapes=CellShapes.rotations(id,boxes);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos p,CollisionContext ctx) {
            return shapes[state.getOptionalValue(FACING).orElse(Direction.EAST).get2DDataValue()];
        }
        @Override public ItemStack getCloneItemStack(LevelReader world,BlockPos p,BlockState state) {
            return new ItemStack(Wildlife.get(SAMPLE));
        }
        @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader world,BlockPos p,Player player) {
            return getCloneItemStack(world,p,state);
        }
    }

    private static final class Bend extends Tube {
        Bend(String id) {
            super(id);
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.EAST));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING); }
        @Override protected BlockState rotate(BlockState state,Rotation r) { return state.setValue(FACING,r.rotate(state.getValue(FACING))); }
        @Override protected BlockState mirror(BlockState state,Mirror m) { return rotate(state,m.getRotation(state.getValue(FACING))); }
    }

    private static BlockState state(String id) { return Shore.block(id).defaultBlockState(); }

    // 同一管道的两端回到地表，不同深度的木管在地下交叉
    private static void pair(BlockPos p,Direction face,int length,int depth,BiConsumer<BlockPos,BlockState> put) {
        for (var end:List.of(p,p.relative(face,length))) {
            put.accept(end,state(RIM));
            for (int y=1;y<depth;y++) put.accept(end.below(y),state(SHAFT));
            put.accept(end.below(depth),state(ELBOW).setValue(FACING,end.equals(p)?face:face.getOpposite()));
        }
        for (int i=1;i<length;i++) put.accept(p.relative(face,i).below(depth),state(RUN).setValue(FACING,face));
    }

    static void structure(BlockPos p,int turns,boolean crossed,BiConsumer<BlockPos,BlockState> put) {
        var face=Rotation.values()[turns].rotate(Direction.EAST);
        pair(p,face,4,2,put);
        if (!crossed) return;
        var across=face.getClockWise();
        pair(p.relative(face,2).relative(across,-2),across,4,4,put);
        var tip=p.relative(face,4).relative(across,2);
        put.accept(tip,state(RIM));
        put.accept(tip.below(),state(SHAFT));
        put.accept(tip.below(2),state(SLANT));
    }

    static int turns(ServerPlayer p) {
        return Math.floorMod(p.getDirection().get2DDataValue()-Direction.EAST.get2DDataValue(),4);
    }

    static boolean earth(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE);
    }

    static boolean grow(WorldGenLevel world,BlockPos p,RandomSource rng) {
        if (p.getY()<=world.getSeaLevel() || !earth(world.getBlockState(p.below()))) return false;
        boolean ancient=rng.nextInt(5)==0;
        int turns=rng.nextInt(4);
        boolean crossed=!ancient && rng.nextBoolean();
        // 坡地上沿等高线选方向，尺寸只抽一次，避免大株因足迹长而几乎消失
        for (int i=0;i<(ancient?4:1);i++)
            if (place(world,p,(turns+i)%4,ancient,crossed)) return true;
        return false;
    }

    private static boolean place(WorldGenLevel world,BlockPos p,int turns,boolean ancient,boolean crossed) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        if (ancient) RootGallery.structure(p,turns,plan::put);
        else structure(p,turns,crossed,plan::put);
        // 先查整段地形，入口保持干燥，避免开凿穿过矿脉、树干、建筑或洞穴
        for (var e:plan.entrySet()) {
            var q=e.getKey();
            if (world.isOutsideBuildHeight(q) || !world.ensureCanWrite(q)) return false;
            var old=world.getBlockState(q);
            if (!old.getFluidState().isEmpty() || old.hasBlockEntity()) return false;
            if (q.getY()<p.getY()) {
                if (!earth(old) && !(ancient && q.getY()==p.getY()-1 && old.isAir()
                        && earth(world.getBlockState(q.below())))) return false;
            } else if (!old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES) && !(ancient && earth(old))) return false;
            if (e.getValue().isAir() && !plan.containsKey(q.above()) && !world.getBlockState(q.above()).isAir()) return false;
        }
        if (ancient) RootNetwork.connect(world,p,turns,plan);
        plan.forEach((q,s)->world.setBlock(q,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE));
        return true;
    }
}
