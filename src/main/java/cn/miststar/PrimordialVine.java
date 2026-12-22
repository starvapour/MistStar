package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class PrimordialVine extends Block {
    static final String ID="primordial_vine", DRY="buried_"+ID, CHIP=ID+"_dried_fragment", NOTE=ID+"_braided_trunk_reach_field_note";
    static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river"), SAND=ResourceLocation.parse("miststar:qiumo_desert");
    static final IntegerProperty PART=IntegerProperty.create("part",0,21);
    static final BooleanProperty ACROSS=BooleanProperty.create("across");
    static final int[][] BED={{0,0,12},{-1,0,13},{-1,-1,14},{-2,-1,13},{-2,-2,15},
            {1,0,16},{1,-1,17},{2,-1,18},{3,-1,16},{3,-2,19},{0,1,20},{0,2,20},{0,3,21}};
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,PrimordialVine::new));
        Shore.parts.put(DRY,Miststar.BLOCKS.register(DRY,Remains::new));
        for (String k:List.of(ID,DRY)) Miststar.FEATURES.register(k,()->new Shore(k));
        for (String k:List.of(CHIP,NOTE)) Wildlife.item(k,()->new Item(new Item.Properties()));
    }
    PrimordialVine() {
        super(Properties.of().strength(.3f).sound(SoundType.WET_GRASS).noCollission().noOcclusion().randomTicks());
        registerDefaultState(defaultBlockState().setValue(PART,1).setValue(ACROSS,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART,ACROSS); }
    static BlockState part(int k,boolean across) {
        return Shore.block(ID).defaultBlockState().setValue(PART,k).setValue(ACROSS,across);
    }
    private static boolean cup(int k) { return k>=6 && k<=8; }
    @Override protected FluidState getFluidState(BlockState s) {
        return cup(s.getValue(PART))?super.getFluidState(s):Fluids.WATER.getSource(false);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        int k=s.getValue(PART);
        if (cup(k)) return box(1,0,1,15,7,15);
        if (k>=3 && k<6) return box(5,0,5,11,16,11);
        if (k<=2) return Shapes.or(box(0,0,0,16,6,16),box(5,6,5,11,16,11));
        return box(0,0,0,16,k==15 || k==19 || k==21?15:k<=11?10:6,16);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        int k=s.getValue(PART);
        var below=w.getBlockState(p.below());
        if (k<3 || k>=9) return below.isFaceSturdy(w,p.below(),Direction.UP);
        return below.is(this) && below.getValue(ACROSS)==s.getValue(ACROSS)
                && (below.getValue(PART)==k%3 || below.getValue(PART)==3+k%3);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        if (d==Direction.DOWN && !s.canSurvive(w,p)) return (cup(s.getValue(PART))?Blocks.AIR:Blocks.WATER).defaultBlockState();
        if (!cup(s.getValue(PART))) w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return s;
    }
    private static boolean braid(int k) { return k>=9 && k<=11; }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player player,
                                                       InteractionHand hand,BlockHitResult hit) {
        if (!held.is(Items.PAPER) || !braid(s.getValue(PART))) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (!w.isClientSide) {
            if (!player.isCreative()) held.shrink(1);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(NOTE)));
            if (player instanceof ServerPlayer sp) Wildlife.award(sp,"river_tracing");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    private static boolean straight(BlockState s,boolean across,boolean positive) {
        if (!(s.getBlock() instanceof PrimordialVine) || s.getValue(ACROSS)!=across) return false;
        int k=s.getValue(PART);
        return k==1 || braid(k) || k==18 || k==(positive?0:2);
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        boolean across=s.getValue(ACROSS);
        var d=across?Direction.SOUTH:Direction.EAST;
        if (!straight(s,across,true) || !w.hasChunkAt(p.relative(d,2))) return;
        var q=p.relative(d);
        if (source(w,q) && w.getBiome(q).is(RIVER) && straight(w.getBlockState(q.relative(d)),across,false)
                && part(18,across).canSurvive(w,q)) w.setBlockAndUpdate(q,part(18,across));
    }
    static boolean source(LevelReader w,BlockPos p) { return w.getBlockState(p).is(Blocks.WATER) && w.getFluidState(p).isSource(); }
    static BlockPos offset(BlockPos p,int x,int z,boolean across) { return across?p.offset(-z,0,x):p.offset(x,0,z); }
    static void layout(BlockPos p,int form,int depth,boolean across,BiConsumer<BlockPos,BlockState> put) {
        if (form==3) {
            for (var a:BED) put.accept(offset(p,a[0],a[1],across),part(a[2],across));
            return;
        }
        if (form==4) {
            for (int i=0;i<3;i++) put.accept(offset(p,i-1,0,across),part(9+i,across));
            return;
        }
        for (int x=0;x<=form*5;x++) {
            var q=offset(p,x,0,across);
            if (x%5!=0) { put.accept(q,part(x%5==4?18:8+x%5,across)); continue; }
            int k=form==0?1:x==0?0:x==form*5?2:1;
            put.accept(q,part(k,across));
            for (int h=1;h<depth;h++) put.accept(q.above(h),part(3+k,across));
            put.accept(q.above(depth),part(6+k,across));
        }
    }
    static void preview(int form,BiConsumer<BlockPos,BlockState> put) {
        if (form==4) put.accept(BlockPos.ZERO,Shore.block(DRY).defaultBlockState());
        else if (form==0) layout(BlockPos.ZERO.below(),0,1,false,put);
        else layout(form==1?new BlockPos(-5,-1,0):BlockPos.ZERO,form==1?2:form==2?4:3,1,false,put);
    }
    static boolean allowed(LevelAccessor w,BlockPos p,ServerPlayer player) {
        if (w.isOutsideBuildHeight(p)) return false;
        if (player!=null) return w.hasChunkAt(p) && player.serverLevel().mayInteract(player,p);
        return w instanceof WorldGenLevel gen && gen.ensureCanWrite(p) && w.getBiome(p).is(RIVER);
    }
    static boolean place(LevelAccessor w,BlockPos p,int form,int depth,boolean across,ServerPlayer player) {
        if (depth<1 || depth>6 || form<0 || form>4) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        layout(p,form,depth,across,plan::put);
        for (var e:plan.entrySet()) {
            var q=e.getKey();
            int k=e.getValue().getValue(PART);
            if (!allowed(w,q,player) || (cup(k)?!w.isEmptyBlock(q):!source(w,q))) return false;
            if ((k<3 || k>=9) && !e.getValue().canSurvive(w,q)) return false;
        }
        plan.forEach((pos,state)->w.setBlock(pos,state,UPDATE_CLIENTS));
        return true;
    }
    static boolean patch(LevelAccessor w,BlockPos top,boolean across,boolean branches,ServerPlayer player) {
        var bed=top;
        int depth=0;
        while (depth<7 && source(w,bed.below())) { bed=bed.below(); depth++; }
        if (depth==0 || depth==7) return false;
        if (branches && place(w,bed,3,depth,across,player)) return true;
        for (boolean rot:new boolean[]{across,!across}) {
            if (place(w,offset(bed,-5,0,rot),2,depth,rot,player)) return true;
            if (place(w,offset(bed,-2,0,rot),1,depth,rot,player)) return true;
            if (place(w,bed,4,depth,rot,player)) return true;
        }
        return place(w,bed,0,depth,across,player);
    }
    static boolean dry(LevelAccessor w,BlockPos top,ServerPlayer player) {
        if (player==null && (!(w instanceof WorldGenLevel gen) || !gen.ensureCanWrite(top) || !w.getBiome(top).is(SAND))) return false;
        var s=Shore.block(DRY).defaultBlockState();
        return !w.isOutsideBuildHeight(top) && (player==null || w.hasChunkAt(top) && player.serverLevel().mayInteract(player,top))
                && w.isEmptyBlock(top) && s.canSurvive(w,top) && w.setBlock(top,s,UPDATE_ALL);
    }
    static boolean debug(ServerPlayer player,BlockPos q) {
        var w=player.serverLevel();
        if (!w.hasChunkAt(q)) return false;
        if (player.isShiftKeyDown()) return dry(w,q.above(),player);
        var top=source(w,q)?q:q.above();
        for (int h=0;h<7 && source(w,top);h++) top=top.above();
        return patch(w,top,player.getDirection().getAxis()==Direction.Axis.Z,player.getOffhandItem().isEmpty(),player);
    }
    static final class Remains extends Block {
        Remains() { super(Properties.of().strength(.15f).sound(SoundType.SAND).noOcclusion()); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return box(0,0,0,16,9,16); }
        @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
            var below=w.getBlockState(p.below());
            return below.is(BlockTags.SAND) && below.isFaceSturdy(w,p.below(),Direction.UP);
        }
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
            return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
        }
    }
}
