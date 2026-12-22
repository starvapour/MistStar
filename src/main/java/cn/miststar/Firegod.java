package cn.miststar;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Firegod extends RotatedPillarBlock {
    static final String ID="firegod_tree", LOG=ID+"_log", LEAVES=ID+"_leaves", BOARD=ID+"_planks";
    static final String SEED=ID+"_rooted_seedling", SHOOT=SEED+"_observation", SAP=ID+"_sap_pigment";
    static final String SAMPLE=ID+"_observation", FRUIT=ID+"_fruit";
    static final BooleanProperty BUD=BooleanProperty.create("bud"), WET=BooleanProperty.create("sap");
    private static final TreeForms FORMS=new TreeForms(ID,"shelter","spire","caldera");
    private static final BlockPos[] SPURS={new BlockPos(-2,2,0),new BlockPos(-1,5,0),new BlockPos(-2,3,0)};
    private static DeferredHolder<Block, Block> fruit;

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,Firegod::new));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Shore.parts.put(SEED,Miststar.BLOCKS.register(SEED,Seedling::new));
        fruit=Miststar.BLOCKS.register(FRUIT,Fruit::new);
        Wildlife.item(SHOOT,()->new BlockItem(Shore.block(SEED),new Item.Properties()));
        Wildlife.item(SAMPLE,()->new Item(new Item.Properties()));
        Wildlife.item(SAP,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,Wild::new);
        Miststar.FEATURES.register(DragonVolcano.ID,DragonVolcano::new);
    }

    Firegod() {
        super(Properties.ofFullCopy(Blocks.OAK_LOG).randomTicks());
        registerDefaultState(defaultBlockState().setValue(BUD,false).setValue(WET,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BUD,WET);
    }

    static void structure(BlockPos base,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var spur=base.offset(SPURS[form].rotate(Rotation.values()[turns]));
        FORMS.place(base,form,turns,(p,s)->put.accept(p,p.equals(base)?s.setValue(WET,true):p.equals(spur)?s.setValue(BUD,true):s));
    }

    static boolean ash(BlockState s) {
        return s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT);
    }

    static boolean grow(WorldGenLevel w,BlockPos p,int form,int turns,boolean wild) {
        var soil=w.getBlockState(p.below());
        if (!ash(soil) || !w.hasChunksAt(p.offset(-5,0,-5),p.offset(5,0,5))) return false;
        if (wild && (!w.getBiome(p).is(DragonVolcano.BIOME) || !w.isEmptyBlock(p))) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(p,form,turns,plan::put);
        for (var q:plan.keySet()) {
            if (w.isOutsideBuildHeight(q) || !w.ensureCanWrite(q)) return false;
            var old=w.getBlockState(q);
            if (q.equals(p) && !wild && old.is(Shore.block(SEED))) continue;
            if (!old.isAir() && (!old.is(BlockTags.REPLACEABLE_BY_TREES) || old.is(BlockTags.LEAVES))) return false;
        }
        plan.forEach((q,s)->w.setBlock(q,s,UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE));
        return true;
    }

    static final class Wild extends Feature<NoneFeatureConfiguration> {
        Wild() { super(NoneFeatureConfiguration.CODEC); }
        @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
            var w=c.level();
            var r=c.random();
            for (int i=0;i<8;i++) {
                var q=c.origin().offset(r.nextInt(9)-4,0,r.nextInt(9)-4);
                int y=w.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,q.getX(),q.getZ());
                if (grow(w,q.atY(y),r.nextInt(3),r.nextInt(4),true)) return true;
            }
            return false;
        }
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                       InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.BRUSH) || !s.getValue(WET)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel level && level.setBlock(p,s.setValue(WET,false),UPDATE_CLIENTS)) {
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SAP)));
            level.playSound(null,p,SoundEvents.WOOD_HIT,SoundSource.BLOCKS,.7f,1f);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    @Override public boolean isRandomlyTicking(BlockState s) { return s.getValue(BUD); }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (r.nextInt(48)==0) bear(w,p);
    }

    static boolean bear(ServerLevel w,BlockPos p) {
        var branch=w.getBlockState(p);
        var q=p.below();
        if (!branch.is(Shore.block(LOG)) || !branch.getValue(BUD) || !w.isEmptyBlock(q)) return false;
        if (!w.setBlockAndUpdate(q,fruit.get().defaultBlockState())) return false;
        w.setBlock(p,branch.setValue(BUD,false),UPDATE_CLIENTS);
        w.scheduleTick(q,fruit.get(),1200);
        return true;
    }

    static final class Fruit extends Block {
        Fruit() { super(Properties.of().noOcclusion().noCollission().sound(SoundType.WOOD).strength(.5f)); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
            return box(4,3,4,12,16,12);
        }
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState adjacent,LevelAccessor w,BlockPos p,BlockPos n) {
            return d==Direction.UP && !adjacent.is(Shore.block(LOG))?Blocks.AIR.defaultBlockState():s;
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) { scatter(w,p,r); }
    }

    // 临终脱柄后只在落点播放局部声光，种子以可拾取幼苗表示
    static void scatter(ServerLevel w,BlockPos p,RandomSource r) {
        if (!w.getBlockState(p).is(fruit.get()) || !w.removeBlock(p,false)) return;
        var q=p;
        while (p.getY()-q.getY()<6 && w.isEmptyBlock(q.below())) q=q.below();
        w.playSound(null,q,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,1.1f,.88f);
        w.sendParticles(ParticleTypes.EXPLOSION,q.getX()+.5,q.getY()+.4,q.getZ()+.5,1,0,0,0,0);
        for (int i=0;i<3;i++) {
            double angle=i*2*Math.PI/3+r.nextDouble()*.6;
            var seed=new ItemEntity(w,q.getX()+.5,q.getY()+.3,q.getZ()+.5,new ItemStack(Wildlife.get(SHOOT)));
            seed.setDeltaMovement(Math.cos(angle)*.52,.35,Math.sin(angle)*.52);
            seed.setDefaultPickUpDelay();
            w.addFreshEntity(seed);
        }
    }

    static final class Seedling extends BushBlock implements BonemealableBlock {
        Seedling() { super(Properties.ofFullCopy(Blocks.OAK_SAPLING).offsetType(OffsetType.NONE)); }
        @Override protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        @Override public boolean canSurvive(BlockState s,LevelReader w,BlockPos p) { return ash(w.getBlockState(p.below())); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
            return box(2.5,0,2.5,14.5,14.5,13.5);
        }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return ash(w.getBlockState(p.below())); }
        @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
        @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
            int first=r.nextInt(3),turns=r.nextInt(4);
            for (int i=0;i<3;i++) if (grow(w,p,(first+i)%3,turns,false)) return;
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (r.nextInt(14)==0 && w.getMaxLocalRawBrightness(p.above())>=9) performBonemeal(w,r,p,s);
        }
    }
}
