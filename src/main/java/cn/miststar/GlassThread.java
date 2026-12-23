package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GlassThread extends Block {
    static final String ID="glass_thread_vine", SAMPLE=ID+"_filament", CROWN="glass_thread_canopy", HOST="glass_thread_host", LOG=HOST+"_log";
    static final IntegerProperty PANEL=IntegerProperty.create("panel",0,14);
    static final BooleanProperty GRAIN=BooleanProperty.create("grain");
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static DeferredHolder<Block, Block> crown;

    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,GlassThread::new));
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,Host::new));
        Shore.parts.put(HOST+"_planks",Miststar.BLOCKS.register(HOST+"_planks",()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        crown=Miststar.BLOCKS.register(CROWN,Curtain::new);
        Wildlife.item(SAMPLE,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,GroveFeature::new);
    }

    GlassThread() { super(Properties.of().strength(1.4f).sound(SoundType.WOOL).noCollission().noOcclusion()); }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return box(1,0,1,15,14.5,15);
    }

    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var bed=p.below();
        return w.getBlockState(bed).isFaceSturdy(w,bed,Direction.UP);
    }

    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos neighbour) {
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }

    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (e instanceof LivingEntity && e.getBoundingBox().intersects(s.getShape(w,p).bounds().move(p)))
            e.makeStuckInBlock(s,new Vec3(.52,1,.52));
    }

    @Override protected void tick(BlockState state,net.minecraft.server.level.ServerLevel w,BlockPos pos,net.minecraft.util.RandomSource random) {
        FoliageMimicInsect.seed(w,pos);
    }

    static final class Curtain extends Block {
        Curtain() { super(Properties.of().strength(1.4f).sound(SoundType.WOOL).noCollission().noOcclusion()); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PANEL); }
        @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
            if (e instanceof LivingEntity) e.makeStuckInBlock(s,new Vec3(.52,1,.52));
        }
    }

    static final class Host extends RotatedPillarBlock {
        Host() {
            super(Properties.ofFullCopy(Blocks.OAK_LOG));
            registerDefaultState(defaultBlockState().setValue(GRAIN,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(GRAIN);
        }
    }

    record Cell(int x,int y,int z,int index) {
        BlockPos at(BlockPos p) { return p.offset(x,y,z); }
        BlockState state() {
            if (index>=0) return crown.get().defaultBlockState().setValue(PANEL,index);
            int code=-1-index;
            return Shore.block(LOG).defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.values()[code/2])
                    .setValue(GRAIN,(code&1)!=0);
        }
    }

    private static boolean open(WorldGenLevel w,BlockPos p,ServerPlayer player) {
        if (w.isOutsideBuildHeight(p)) return false;
        if (player==null) {
            if (!w.ensureCanWrite(p) || !w.getBiome(p).is(ISLES)) return false;
        } else if (!player.mayBuild() || !w.hasChunkAt(p) || !player.level().getWorldBorder().isWithinBounds(p) || !player.level().mayInteract(player,p)) return false;
        return w.isEmptyBlock(p);
    }

    // 两根和根边的低丝同高，完整检查后才写入
    static boolean grow(WorldGenLevel w,BlockPos base,Cell[] cells,ServerPlayer player) {
        var low=base.east();
        if (!open(w,low,player)) return false;
        for (var cell:cells) {
            var q=cell.at(base);
            if (!open(w,q,player)) return false;
            if (player!=null && cell.index()<0 && !player.level().isUnobstructed(cell.state(),q,CollisionContext.empty())) return false;
        }
        for (var p:new BlockPos[]{base,low,base.east(6)}) {
            var bed=p.below();
            var s=w.getBlockState(bed);
            if (!s.isFaceSturdy(w,bed,Direction.UP)) return false;
            if (player==null && !s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND)) return false;
        }
        for (var cell:cells) w.setBlock(cell.at(base),cell.state(),2);
        return w.setBlock(low,Shore.block(ID).defaultBlockState(),2);
    }

    static boolean admin(ServerPlayer player,BlockPos p) {
        return grow(player.serverLevel(),p,player.isShiftKeyDown()?GlassThreadCells.STEP:GlassThreadCells.SADDLE,player);
    }

    static final class GroveFeature extends Feature<NoneFeatureConfiguration> {
        GroveFeature() { super(NoneFeatureConfiguration.CODEC); }
        @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            var w=context.level();
            var p=context.origin();
            if (p.getY()<=w.getSeaLevel()) return false;
            var cells=context.random().nextBoolean()?GlassThreadCells.STEP:GlassThreadCells.SADDLE;
            if(!grow(w,p.west(3),cells,null))return false;
            w.scheduleTick(p.west(2),Shore.block(ID),80);
            return true;
        }
    }
}
