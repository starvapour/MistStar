package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class DeadThunderwood extends RotatedPillarBlock {
    static final String ID="thunderwood_mottled_standing_remains",LOG=ID+"_log",NEEDLES=ID+"_needles",END=ID+"_chipped_end";
    static final String CHIP="thunderwood_hollow_relic_chip",LEAF="prismatic_deadthorn_leaf";
    static final IntegerProperty MOTTLE=IntegerProperty.create("mottle",0,3);
    static final BooleanProperty BORE=BooleanProperty.create("bore");
    static final DirectionProperty TIP=BlockStateProperties.HORIZONTAL_FACING;
    private record Cell(int x,int y,int z,String kind,int mottle,String axis) {}
    private static final Cell[] TREE;
    static {
        try (var input=DeadThunderwood.class.getResourceAsStream("/assets/miststar/assembly/"+ID+".json");
             var reader=new InputStreamReader(input,StandardCharsets.UTF_8)) {
            TREE=new Gson().fromJson(reader,Cell[].class);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,DeadThunderwood::new));
        Shore.parts.put(END,Miststar.BLOCKS.register(END,Chipped::new));
        Shore.parts.put(NEEDLES,Miststar.BLOCKS.register(NEEDLES,Needles::new));
        Wildlife.item(CHIP,()->new Item(new Item.Properties()));
        Wildlife.item(LEAF,()->new Item(new Item.Properties()));
    }

    DeadThunderwood() {
        super(Properties.ofFullCopy(Blocks.OAK_LOG).strength(.4f));
        registerDefaultState(defaultBlockState().setValue(BORE,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(MOTTLE,BORE);
    }

    static void structure(BlockPos base,int turns,boolean wild,BiConsumer<BlockPos,BlockState> put) {
        var rotation=Rotation.values()[turns];
        for (var c:TREE) {
            var state=Shore.block(ID+"_"+c.kind).defaultBlockState();
            if (state.is(Shore.block(END))) state=state.setValue(TIP,Direction.EAST);
            else {
                state=state.setValue(MOTTLE,c.mottle);
                if (c.axis!=null) state=state.setValue(AXIS,Direction.Axis.byName(c.axis))
                        .setValue(BORE,wild && c.x==0 && c.y==2 && c.z==0);
            }
            put.accept(base.offset(new BlockPos(c.x,c.y,c.z).rotate(rotation)),state.rotate(rotation));
        }
    }

    static boolean wild(WorldGenLevel w,BlockPos p) {
        // 保留活树生成次序与随机流，仅在未成林的旧点位试放枯树
        return Math.floorMod(net.minecraft.util.Mth.getSeed(p)^w.getSeed(),5)==0
                && Thunderwood.site(w,p) && place(w,p,null);
    }

    static boolean place(WorldGenLevel w,BlockPos p,Player player) {
        if (!w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(p,Math.floorMod(p.hashCode(),4),player==null,plan::put);
        for (var at:plan.keySet()) if (!Stormlink.allowed(w,at,player)) return false;
        return Thunderwood.fit(w,p,plan,player);
    }

    @Override public boolean isRandomlyTicking(BlockState s) { return s.getValue(BORE); }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (r.nextInt(8)==0 && PlanetEcology.nativeWorld(w) && w.getBiome(p).is(Stormlink.HOME)
                && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && !LocalWeather.ambient(w,p.above()).thunder()) emerge(w,p);
    }

    static boolean emerge(ServerLevel w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var s=w.getBlockState(p);
        if (!s.is(Shore.block(LOG)) || !s.getValue(BORE)
                || !LacquerBorer.vacant(w,p) || !LacquerBorer.onBranch(w,p)) return false;
        // 一株枯树只允许一处孔道出虫一次
        w.setBlock(p,s.setValue(BORE,false),UPDATE_CLIENTS);
        return true;
    }

    static final class Needles extends Block {
        Needles() { super(Properties.ofFullCopy(Blocks.OAK_LEAVES).strength(.05f).noOcclusion()); }
        @Override public boolean isRandomlyTicking(BlockState s) { return false; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(MOTTLE); }
    }

    static final class Chipped extends Block {
        Chipped() {
            // A chipped end has a horizontal tip, not the log axis used by vanilla's map colour.
            super(Properties.ofFullCopy(Blocks.OAK_LOG).mapColor(net.minecraft.world.level.material.MapColor.TERRACOTTA_BROWN)
                    .strength(.18f).noOcclusion());
            registerDefaultState(defaultBlockState().setValue(TIP,Direction.EAST));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(TIP); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(TIP,ctx.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(TIP,r.rotate(s.getValue(TIP))); }
        @Override protected BlockState mirror(BlockState s,Mirror m) { return s.setValue(TIP,m.mirror(s.getValue(TIP))); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return switch(s.getValue(TIP)) {
                case EAST -> box(0,1,1,14,15,15);
                case SOUTH -> box(1,1,0,15,15,14);
                case WEST -> box(2,1,1,16,15,15);
                default -> box(1,1,2,15,15,16);
            };
        }
    }
}
