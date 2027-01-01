package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class JawreedArch extends Block implements HarvestTempo.Growth {
    static final String ID="jawreed_arch";
    static final IntegerProperty PART=IntegerProperty.create("part",0,10);
    static final BooleanProperty ALONG_Z=BooleanProperty.create("along_z");
    static final BooleanProperty RIPE=WildPlants.Cane.RIPE;
    static final int FLOWER=4;
    private static final int[] X={0,4,0,1,2,3,4,1,2,3,4};
    private static final int[] Y={0,0,1,1,1,1,1,2,2,2,2};
    private static final VoxelShape ACROSS=box(0,0,2,16,16,14),LENGTHWISE=box(2,0,0,14,16,16);
    static DeferredHolder<Block, Block> BLOCK;

    JawreedArch() {
        super(Properties.ofFullCopy(Blocks.SUGAR_CANE).noCollission().noOcclusion());
        registerDefaultState(defaultBlockState().setValue(PART,0).setValue(ALONG_Z,false).setValue(RIPE,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART,ALONG_Z,RIPE); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos pos,CollisionContext context) {
        return s.getValue(ALONG_Z)?LENGTHWISE:ACROSS;
    }
    @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) {
        return new ItemStack(Wildlife.get("jawreed"));
    }
    private static boolean bank(BlockGetter level,BlockPos base,boolean riverbank) {
        var soil=level.getBlockState(base.below());
        return (soil.is(BlockTags.DIRT) || soil.is(BlockTags.SAND) || riverbank && (soil.is(Blocks.CLAY) || soil.is(Blocks.GRAVEL)))
                && soil.isFaceSturdy(level,base.below(),Direction.UP);
    }
    private static BlockPos cell(BlockPos base,Direction axis,int i) {
        return base.relative(axis,X[i]).above(Y[i]);
    }
    // 天然浅滩只用一格深的静水，窄水道或没有绕流空间的河槽不垫岸
    private static boolean shoal(WorldGenLevel level,BlockPos far,Direction dir) {
        var water=far.below();
        var state=level.getBlockState(water);
        if (!state.is(Blocks.WATER) || !state.getFluidState().isSource() || !bank(level,water,true)) return false;
        if (!level.hasChunksAt(water.offset(-1,0,-1),water.offset(1,0,1))) return false;
        var left=water.relative(dir.getCounterClockWise());
        var right=water.relative(dir.getClockWise());
        return level.isWaterAt(left) && level.isWaterAt(right)
                && (level.isWaterAt(left.relative(dir)) && level.isWaterAt(left.relative(dir,-1))
                || level.isWaterAt(right.relative(dir)) && level.isWaterAt(right.relative(dir,-1)));
    }

    private record Landing(BlockPos base,Direction axis,BlockPos bed) {}

    // 只在天然落点检查花心间距，边界外的未知水岸不能当成空地
    private static boolean spaced(WorldGenLevel level,BlockPos flower) {
        for (var q:BlockPos.withinManhattan(flower,4,4,4)) {
            if (flower.distSqr(q)>=25 || level.isOutsideBuildHeight(q)) continue;
            if (!level.hasChunkAt(q) || !level.ensureCanWrite(q) || bloom(level.getBlockState(q))) return false;
        }
        return true;
    }

    // 每处先找完整双岸，只有没有对岸时才允许在一格浅滩上形成淤土
    static boolean natural(WorldGenLevel level,BlockPos origin) {
        Landing fallback=null;
        var biome=Grove.biomeAt(level,origin);
        for (var start:BlockPos.withinManhattan(origin,2,0,2)) {
            if (!level.hasChunkAt(start) || !level.ensureCanWrite(start) || !level.isEmptyBlock(start) || !bank(level,start,true)) continue;
            direction: for (var dir:Direction.Plane.HORIZONTAL) {
                var far=start.relative(dir,4);
                if (!level.hasChunkAt(far) || !level.ensureCanWrite(far)) continue;
                if (!level.getBlockState(start.relative(dir).below()).is(Blocks.WATER)) continue;
                boolean dry=bank(level,far,true);
                if (!dry && (fallback!=null || !shoal(level,far,dir))) continue;
                var axis=dir.getAxis()==Direction.Axis.Z?Direction.SOUTH:Direction.EAST;
                var base=dir==axis?start:far;
                if (!clear(level,base,axis,null,null)) continue;
                for (int i=0;i<=4;i++)
                    if (!biome.equals(Grove.biomeAt(level,base.relative(axis,i)))) continue direction;
                if (!spaced(level,cell(base,axis,FLOWER))) continue;
                if (dry) {
                    place(level,base,axis);
                    return true;
                }
                fallback=new Landing(base.immutable(),axis,far.below());
            }
        }
        if (fallback==null || !level.setBlock(fallback.bed(),Blocks.COARSE_DIRT.defaultBlockState(),2)) return false;
        place(level,fallback.base(),fallback.axis());
        return true;
    }

    private static void place(LevelAccessor level,BlockPos base,Direction axis) {
        var arch=BLOCK.get().defaultBlockState().setValue(ALONG_Z,axis==Direction.SOUTH);
        for (int i=0;i<X.length;i++) level.setBlock(cell(base,axis,i),arch.setValue(PART,i),2);
    }

    // 两侧从同一个坐标原点重建，负方向起种时花朵仍在正中央
    static boolean grow(LevelAccessor level,BlockPos start,ServerPlayer player,boolean planted) {
        // 羽毛可借两处现成河岸架拱，人工放置始终不填浅滩
        boolean feather=!planted && player!=null && player.isCreative();
        if (!bank(level,start,feather)) return false;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var far=start.relative(dir,4);
            if (level instanceof WorldGenLevel region && !region.ensureCanWrite(far)) continue;
            if (!level.hasChunkAt(far) || !bank(level,far,feather)) continue;
            boolean z=dir.getAxis()==Direction.Axis.Z;
            var axis=z?Direction.SOUTH:Direction.EAST;
            var base=dir==axis?start:far;
            if (!clear(level,base,axis,player,planted?start:null)) continue;
            place(level,base,axis);
            if (level instanceof ServerLevel w) {
                var flower=cell(base,axis,FLOWER);
                var jawreed=((BlockItem)Wildlife.get("jawreed")).getBlock();
                int left=HarvestTempo.get(w).remaining(start,jawreed);
                if (left>0) HarvestTempo.get(w).clear(start);
                HarvestTempo.start(w,flower,left>0?left:HarvestTempo.Cycle.SOFT.duration(w));
            }
            return true;
        }
        return false;
    }
    private static boolean clear(LevelAccessor level,BlockPos base,Direction axis,ServerPlayer player,BlockPos existing) {
        if (level.isOutsideBuildHeight(base.above(2))) return false;
        for (int n=1;n<=3;n++) {
            var p=base.relative(axis,n);
            if (!level.getBlockState(p.below()).is(Blocks.WATER) || !level.isEmptyBlock(p)) return false;
        }
        for (int i=0;i<X.length;i++) {
            var p=cell(base,axis,i);
            if (player!=null && !player.serverLevel().mayInteract(player,p)) return false;
            if (existing!=null && (p.equals(existing) || p.equals(existing.above()))) continue;
            if (!level.isEmptyBlock(p)) return false;
        }
        return true;
    }
    static boolean bloom(BlockState s) { return s.is(BLOCK.get()) && s.getValue(PART)==FLOWER; }

    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor level,BlockPos pos,BlockPos q) {
        if (!level.isClientSide() && !other.is(this)) level.scheduleTick(pos,this,1);
        return s;
    }
    @Override protected void tick(BlockState s,ServerLevel level,BlockPos pos,RandomSource random) {
        int part=s.getValue(PART);
        var axis=s.getValue(ALONG_Z)?Direction.SOUTH:Direction.EAST;
        var base=pos.relative(axis,-X[part]).below(Y[part]);
        if (!level.hasChunkAt(base) || !level.hasChunkAt(base.relative(axis,4))) {
            level.scheduleTick(pos,this,40);
            return;
        }
        boolean whole=bank(level,base,true) && bank(level,base.relative(axis,4),true);
        for (int i=0;whole && i<X.length;i++) {
            var next=level.getBlockState(cell(base,axis,i));
            whole=next.is(this) && next.getValue(PART)==i && next.getValue(ALONG_Z)==s.getValue(ALONG_Z);
        }
        if (!whole) level.destroyBlock(pos,true);
    }
    @Override public boolean isRandomlyTicking(BlockState s) { return s.getValue(PART)==FLOWER && !s.getValue(RIPE); }
    @Override protected void randomTick(BlockState s,ServerLevel level,BlockPos pos,RandomSource random) {
        if (bloom(s) && !s.getValue(RIPE) && !HarvestTempo.growing(level,pos,this))
            HarvestTempo.start(level,pos,HarvestTempo.Cycle.SOFT);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!bloom(s)) return false;
        if (stage==2) w.setBlockAndUpdate(p,s.setValue(RIPE,true));
        return true;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (!bloom(s)) return InteractionResult.PASS;
        if (!s.getValue(RIPE)) {
            if (player.getMainHandItem().isEmpty()) HarvestTempo.waiting(level,pos,this,player,"message.miststar.harvest.plant.sugar");
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world) {
            if (level.getBlockState(pos)!=s || !level.setBlockAndUpdate(pos,s.setValue(RIPE,false))) return InteractionResult.FAIL;
            HarvestTempo.start(world,pos,HarvestTempo.Cycle.SOFT);
            popResource(level,pos,new ItemStack(Items.SUGAR));
            Wildlife.award(player,"river_jaws");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
