package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

/** Chapter 427. Only the mushroom is solid enough to target. Airborne spores stay cosmetic. */
final class Bubblecap extends Block {
    static final String ID="bubblecap_mushroom_patch", FOOD="bubble_cap";
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:xiankong_mountain");
    static final IntegerProperty FORM=IntegerProperty.create("form",0,3);
    private static final VoxelShape[] SHAPES=shapes();
    private record Layout(Map<String,int[][]> render_boxes_16) {}
    private static VoxelShape[] shapes() {
        try (var in=Bubblecap.class.getResourceAsStream("/assets/miststar/assembly/"+ID+".json");
             var reader=new InputStreamReader(java.util.Objects.requireNonNull(in),StandardCharsets.UTF_8)) {
            var data=new Gson().fromJson(reader,Layout.class);
            var out=new VoxelShape[4];
            int i=0;
            for (String name:new String[]{"arc","fold","rill"}) {
                var shape=Shapes.empty();
                for (int[] b:data.render_boxes_16.get(name))
                    shape=Shapes.joinUnoptimized(shape,box(b[0],b[1],b[2],b[3],b[4],b[5]),BooleanOp.OR);
                out[i++]=shape.optimize();
            }
            out[3]=out[0];
            return out;
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,Bubblecap::new));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    Bubblecap() {
        super(Properties.of().sound(SoundType.GRASS).instabreak().noOcclusion().noCollission().randomTicks().pushReaction(PushReaction.DESTROY));
    }
    static BlockState colony(int form) { return Shore.block(ID).defaultBlockState().setValue(FORM,form); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORM); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return SHAPES[s.getValue(FORM)]; }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return ctx.getLevel().getFluidState(ctx.getClickedPos()).isEmpty()?colony(ctx.getLevel().getRandom().nextInt(3)):null;
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack) {
        if (placer instanceof ServerPlayer sp && !sp.isCreative() && w.getBiome(p).is(HOME))
            Wildlife.award(sp,"return_the_caps");
    }
    static boolean place(LevelAccessor w,BlockPos p,int form,ServerPlayer player) {
        if (w.isOutsideBuildHeight(p)) return false;
        if (player!=null) {
            if (!w.hasChunkAt(p) || !player.serverLevel().mayInteract(player,p)) return false;
        } else {
            if (w instanceof WorldGenLevel gen && !gen.ensureCanWrite(p)) return false;
            var ground=w.getBlockState(p.below());
            if (!w.getBiome(p).is(HOME) || !(ground.is(BlockTags.DIRT) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                    || ground.is(Blocks.GRAVEL) || ground.is(Blocks.CALCITE) || ground.is(Blocks.TUFF))) return false;
        }
        var s=colony(form);
        return w.isEmptyBlock(p) && s.canSurvive(w,p) && w.setBlock(p,s,UPDATE_CLIENTS);
    }
    static boolean patch(WorldGenLevel w,BlockPos p,RandomSource r) {
        var d=Direction.Plane.HORIZONTAL.getRandomDirection(r);
        int n=0;
        for (int i=-2;i<=2;i++) {
            var q=p.relative(d,i);
            int form=r.nextInt(3);
            if (place(w,q,form,null) || place(w,q.above(),form,null) || place(w,q.below(),form,null)) n++;
        }
        return n>0;
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (r.nextInt(25)!=0 || !PlanetEcology.nativeWorld(w) || !w.getBiome(p).is(HOME)
                || !w.hasChunksAt(p.offset(-4,-1,-4),p.offset(4,1,4))) return;
        int count=0;
        for (var q:BlockPos.betweenClosed(p.offset(-4,-1,-4),p.offset(4,1,4)))
            if (w.getBlockState(q).is(this) && ++count>=5) return;
        var spot=p.offset(r.nextInt(5)-2,r.nextInt(3)-1,r.nextInt(5)-2);
        if (w.getWorldBorder().isWithinBounds(spot)) place(w,spot,r.nextInt(3),null);
    }
}
