package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Shore extends Feature<NoneFeatureConfiguration> {
    static final Map<String,DeferredHolder<Block, Block>> parts=new LinkedHashMap<>();
    private static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private final String id;
    Shore(String id) { super(NoneFeatureConfiguration.CODEC); this.id=id; }
    static Block block(String id) { return parts.get(id).get(); }

    // In a feature pass, even a dry run of ensureCanWrite logs a far-chunk error.
    static boolean canWrite(LevelReader world,BlockPos pos) {
        if (world instanceof WorldGenRegion region && region.getCenter().getChessboardDistance(new ChunkPos(pos))
                > ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES).blockStateWriteRadius()) return false;
        return !(world instanceof WorldGenLevel gen) || gen.ensureCanWrite(pos);
    }

    static void register() {
        BloomSeed.register();
        VaporTree.register();
        Clearspace.register();
        NeuralTree.register();
        Highforest.register();
        CliffShadowTree.register();
        DeadThunderwood.register();
        Thunderwood.register();
        ThunderChime.register();
        parts.put(SnowMembrane.ID,Miststar.BLOCKS.register(SnowMembrane.ID,SnowMembrane::new));
        Wildlife.item(SnowMembrane.SAMPLE,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(SnowMembrane.ID,()->new Shore(SnowMembrane.ID));
        ThawTree.register();
        Ironbark.register();
        StoneStrings.register();
        HeartwoodCoin.register();
        Grove.register();
        CoastalFlora.register();
        CurtainAnemone.register();
        PrimordialVine.register();
        HollowVine.register();
        TallGrass.register();
        SpireSkein.register();
        SeafloorVelvet.register();
        Bubblecap.register();
        Vinefruit.register();
        GhostfireAnt.register();
        MountainBristle.register();
        DrakeNook.register();
        CanyonSapling.register();
        CliffSeedling.register();
        Firegod.register();
        Stormlink.register();
        GlassThread.register();
        for (String color:ValleyCrystal.COLORS) {
            String key="tianming_crystal_"+color;
            parts.put(key,Miststar.BLOCKS.register(key,ValleyCrystal::new));
            Wildlife.item(key+"_shard",()->new Item(new Item.Properties()));
        }
        parts.put(Starplate.ID,Miststar.BLOCKS.register(Starplate.ID,Starplate::new));
        parts.put(StarLamp.ID,Miststar.BLOCKS.register(StarLamp.ID,StarLamp::new));
        parts.put(DishBasin.ID,Miststar.BLOCKS.register(DishBasin.ID,DishBasin::new));
        WhiteStoneStatue.register();
        Wildlife.item(Starplate.SHARD,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(NeuralGrove.ID,()->new Shore(NeuralGrove.ID));
        Miststar.FEATURES.register(FissureMoss.CAVE,()->new Shore(FissureMoss.CAVE));
        Miststar.FEATURES.register(Starplate.VALLEY,()->new Shore(Starplate.VALLEY));
        parts.put(SaltFlat.ID,Miststar.BLOCKS.register(SaltFlat.ID,SaltFlat::new));
        Miststar.FEATURES.register(SaltFlat.ID,()->new Shore(SaltFlat.ID));
        parts.put(LightPlatform.ID,Miststar.BLOCKS.register(LightPlatform.ID,LightPlatform::new));
        Miststar.FEATURES.register(LightPlatform.ID,()->new Shore(LightPlatform.ID));
        DullSedge.register();
        DuskCarpet.register();
        WatermoonMat.register();
        SiphonAlgae.register();
        ReactiveFlora.register();
        PhantomTree.register();
        parts.put(LuminousColony.ID,Miststar.BLOCKS.register(LuminousColony.ID,LuminousColony::new));
        Wildlife.item(LuminousColony.DUST,LuminousColony.Powder::new);
        Miststar.FEATURES.register(LuminousColony.ID,()->new Shore(LuminousColony.ID));
        SaltTree.register();
        for (String part : List.of("root","trunk","hub","branch","foliage","pool","rim","corner"))
            parts.put("rain_canopy_"+part,Miststar.BLOCKS.register("rain_canopy_"+part,()->new Canopy(part)));
        parts.put("indigo_mat_soil",Miststar.BLOCKS.register("indigo_mat_soil",NativeMeadow.Soil::new));
        parts.put("line_leaf_grass",Miststar.BLOCKS.register("line_leaf_grass",NativeMeadow.Grass::new));
        parts.put("indigo_mat_grass",Miststar.BLOCKS.register("indigo_mat_grass",Indigo::new));
        parts.put("dish_bloom",Miststar.BLOCKS.register("dish_bloom",DishBloom::new));
        parts.put(FissureMoss.WILD,Miststar.BLOCKS.register(FissureMoss.WILD,FissureMoss::new));
        parts.put(FissureMoss.ROOT,Miststar.BLOCKS.register(FissureMoss.ROOT,FissureMoss.Heart::new));
        parts.put("resin_grass",Miststar.BLOCKS.register("resin_grass",Resin::new));
        parts.put(BloomPlanter.ID,Miststar.BLOCKS.register(BloomPlanter.ID,BloomPlanter::new));
        parts.put("cloud_bloom_flower",Miststar.BLOCKS.register("cloud_bloom_flower",Bloom::new));
        parts.put(RiftFossil.COLONY,Miststar.BLOCKS.register(RiftFossil.COLONY,()->new RiftFossil(true)));
        parts.put(RiftFossil.ID,Miststar.BLOCKS.register(RiftFossil.ID,()->new RiftFossil()));
        parts.put(Tower.FRAGMENT,Miststar.BLOCKS.register(Tower.FRAGMENT,BrokenTower::new));
        parts.put("white_tower_coral",Miststar.BLOCKS.register("white_tower_coral",Tower::new));
        parts.put(BroodShell.ID,Miststar.BLOCKS.register(BroodShell.ID,BroodShell::new));
        parts.put(HUSK,Miststar.BLOCKS.register(HUSK,Husk::new));
        parts.put("vapor_cloud_fruit",Miststar.BLOCKS.register("vapor_cloud_fruit",Fruit::new));
        parts.put(Geocarp.ID,Miststar.BLOCKS.register(Geocarp.ID,Geocarp::new));
        for (String id : List.of("floating_trileaf"))
            parts.put(id,Miststar.BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_BLOCK).noOcclusion().noCollission())));
        Frontier.register();
        for (String key : parts.keySet()) {
            if (key.equals(PrimordialVine.ID) || key.equals(PrimordialVine.DRY)) continue;
            if (key.equals(WatermoonMat.ID)) {
                Wildlife.item(key,()->new PlaceOnWaterBlockItem(block(key),new Item.Properties()));
                continue;
            }
            if (key.equals(SeafloorVelvet.ID)) continue;
            if (key.equals(HollowVine.ID)) continue;
            if (key.equals(StasisTree.FRAME)) continue;
            if (key.equals(SpireSkein.ID)) continue;
            if (key.equals(Vinefruit.ID) || key.equals(Vinefruit.WHOLE) || key.equals(Vinefruit.JUICE)) continue;
            if (key.startsWith(DrakeNook.ID) || key.equals(DrakeNook.CACHE)) continue;
            if (Highforest.part(key)) continue;
            if (key.equals(GhostfireAnt.NEST) || key.equals(ThawTree.SOIL)) continue;
            if (key.equals(MountainBristle.ID) || key.equals(MountainBristle.YOUNG) || key.equals(Stormlink.ID) || key.equals(Firegod.SEED) || key.equals(CanyonSapling.ID) || key.equals(CliffSeedling.ID) || Grove.part(key) || key.equals(FissureMoss.ROOT)) continue;
            if (key.equals(ThawTree.ID) || key.startsWith(Ironbark.ID+"_")
                    || key.startsWith(Frontier.SAND) && !key.endsWith("_foot")
                    || key.startsWith(Frontier.GLOW) && !key.endsWith("_0")
                    || key.startsWith("starphantom_tree_") && !PhantomTree.item(key)) {
                Wildlife.item(key,()->new TreePart.PieceItem(block(key)));
                continue;
            }
            if (key.equals("floating_trileaf") || key.equals("vapor_cloud_fruit")) {
                String material=key+(key.equals("floating_trileaf")?"_specimen":"_whole");
                Wildlife.item(material,()->key.equals("floating_trileaf") ? new Trileaf.Specimen() : new BlockItem(block(key),new Item.Properties()));
            } else if (key.equals("dish_bloom")) Wildlife.item(key,()->new PlaceOnWaterBlockItem(block(key),new Item.Properties()));
            else if (key.equals("cloud_bloom_flower")) Wildlife.item(key,()->new Bloom.FlowerItem(block(key)));
            else Wildlife.item(key,()->new BlockItem(block(key),new Item.Properties()));
        }
        // The ash bed is a brush site only. Keep it out of the BlockItem loop.
        ReefStratum.register();
        InvertedRoot.register();
        SaplingNursery.register();
        Hostwood.register();
        WritingDesk.register();
        Wildlife.item("resin_grass_resin",()->new HoneycombItem(new Item.Properties()));
        for (String key : List.of("starphantom_silver_leaf_sample","nightglow_butterfly_wing","sea_salt_tree_crystals","rain_canopy_nectar","dish_bloom_disc","cloud_bloom_pollen","adhesive_gourd_slurry"))
            Wildlife.item(key,()->new Item(new Item.Properties()));
        parts.put(TramVine.ID,Miststar.BLOCKS.register(TramVine.ID,TramVine::new));
        Wildlife.item(TramVine.TUFT,TramVine.Tuft::new);
        Wildlife.item("stone_fissure_moss_sprig",Sprig::new);
        for (String key : List.of(TramVine.ID,RiftFossil.ID,RiftFossil.COLONY,"starphantom_tree","sea_salt_tree","rain_canopy_tree","adhesive_gourd","white_tower_coral","vapor_cloud_fruit","floating_trileaf","resin_grass","dish_bloom","indigo_mat_grass","stone_fissure_moss"))
            Miststar.FEATURES.register(key,()->new Shore(key));
    }

    static void structure(BlockPos base,BiConsumer<BlockPos,BlockState> put) {
        put.accept(base,block("rain_canopy_root").defaultBlockState().setValue(Grove.MATURE,true));
        for (int y=1;y<10;y++) put.accept(base.above(y),block("rain_canopy_trunk").defaultBlockState());
        var hub=base.above(10);
        put.accept(hub,block("rain_canopy_hub").defaultBlockState());
        // 枝杈托住九格池底，外圈叶柄与木缘同高
        for (var q:BlockPos.betweenClosed(hub.offset(-1,1,-1),hub.offset(1,1,1)))
            put.accept(q.immutable(),block("rain_canopy_pool").defaultBlockState());
        for (var d:Direction.Plane.HORIZONTAL) {
            put.accept(hub.relative(d),block("rain_canopy_branch").defaultBlockState().setValue(FACE,d));
            var edge=hub.above().relative(d,2);
            var side=d.getCounterClockWise();
            put.accept(edge.relative(side,2),block("rain_canopy_corner").defaultBlockState().setValue(FACE,d));
            for (int i=-1;i<=1;i++) {
                var rim=edge.relative(side,i);
                put.accept(rim,block("rain_canopy_rim").defaultBlockState().setValue(FACE,d));
                put.accept(rim.relative(d),block("rain_canopy_foliage").defaultBlockState().setValue(FACE,d));
            }
        }
    }

    static boolean tree(LevelAccessor level,BlockPos base,boolean wild) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,plan::put);
        // 先核对整棵树的空间，避免只生成半边树冠
        for (var p : plan.keySet()) {
            if (level.isOutsideBuildHeight(p)) return false;
            if (!wild && p.equals(base)) continue;
            if (!level.isEmptyBlock(p) && !level.getBlockState(p).is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        }
        plan.forEach((p,s)->level.setBlock(p,s,2));
        stockPool(level,base);
        return true;
    }

    static void stockPool(LevelAccessor level,BlockPos base) {
        for (int i=-1;i<=1;i++) {
            var fish=Wildlife.GOLD.get().create(((ServerLevelAccessor)level).getLevel());
            fish.moveTo(base.getX()+.5+i,base.getY()+11.4,base.getZ()+.5+i*.6,0,0);
            fish.setPersistenceRequired();
            level.addFreshEntity(fish);
        }
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var world=context.level();
        var p=context.origin();
        if (id.equals(IceCurtain.ID)) return IceCurtain.place(world,p);
        if (id.equals(NeuralGrove.ID)) return NeuralGrove.place(world,p,context.random());
        if (id.equals("mixed_grove")) return Grove.populate(world,p,context.random());
        if (id.equals(Thunderwood.ID)) return DeadThunderwood.wild(world,p) || Thunderwood.grow(world,p,0);
        if (id.equals(CliffShadowTree.ID)) return CliffShadowTree.wild(world,p);
        if (id.equals(SnowMembrane.ID)) return SnowMembrane.fissure(world,p);
        if (id.equals(Starplate.VALLEY)) return TianmingValley.place(world,p,context.random());
        if (id.equals(SaltFlat.ID)) return SaltFlat.patch(world,p,context.random());
        if (id.equals(LightPlatform.ID)) return LightPlatform.patch(world,p,context.random());
        if (id.equals(DuskCarpet.ID)) return false;
        if (id.equals(WatermoonMat.ID)) return false;
        if (id.equals(SiphonAlgae.ID)) return false;
        if (id.equals(ReactiveFlora.GRASS)) return false;
        if (id.equals(ReactiveFlora.FRUIT)) return ReactiveFlora.wild(world,p,id);
        if (id.equals(SpireTree.ID)) return SpireTree.wild(world,p);
        if (id.equals(CurtainAnemone.ID)) return CurtainAnemone.patch(world,p);
        if (id.equals(PrimordialVine.ID)) return PrimordialVine.patch(world,p,context.random().nextBoolean(),context.random().nextBoolean(),null);
        if (id.equals(PrimordialVine.DRY)) return PrimordialVine.dry(world,p,null);
        if (id.equals(HollowVine.ID)) return HollowVine.plant(world,p,null);
        if (id.equals(TallGrass.ID)) return TallGrass.patch(world,p,context.random());
        if (id.equals(StasisTree.ID)) return StasisTree.wild(world,p);
        if (id.equals(SeafloorVelvet.ID)) return SeafloorVelvet.patch(world,p,context.random());
        if (id.equals(Bubblecap.ID)) return Bubblecap.patch(world,p,context.random());
        if (id.equals(Vinefruit.ID)) return Vinefruit.wild(world,p);
        if (id.equals(GhostfireAnt.NEST)) return GhostfireAnt.nest(world,p);
        if (id.equals(Ghostface.ID)) return Ghostface.wild(world,p);
        if (id.equals(MountainBristle.ID)) return MountainBristle.patch(world,p);
        if (id.equals(DrakeNook.ID)) return DrakeNook.place(world,p);
        if (id.equals(CanyonSapling.ID)) return CanyonSapling.patch(world,p);
        if (id.equals(CliffSeedling.ID)) return CliffSeedling.patch(world,p);
        if (id.equals(CoastalFlora.FELT) || CoastalFlora.SAMPLES.containsKey(id)) return CoastalFlora.patch(world,p,id);
        var below=world.getBlockState(p.below());
        if (id.equals("indigo_mat_grass")) return NativeMeadow.patch(world,p,context.random(),true,true);
        if (id.equals(Frontier.SAND) || id.equals(Frontier.GLOW)) return Frontier.grow(world,p,id.equals(Frontier.SAND),true);
        if (id.equals(LuminousColony.ID)) return LuminousColony.patch(world,p,context.random());
        if (id.equals(Frontier.GRASS)) return Frontier.patch(world,p);
        if (id.equals("starphantom_tree")) return PhantomTree.wild(world,p,context.random());
        if (id.equals("sea_salt_tree")) return SaltTree.wild(world,p);
        if (id.equals(Ironbark.ID)) return Ironbark.grow(world,p,context.random());
        if (id.equals(InvertedRoot.ID)) return InvertedRoot.grow(world,p,context.random());
        if (id.equals(Hostwood.ID)) return Hostwood.grow(world,p,context.random().nextInt(2),context.random().nextInt(4));
        if (id.equals(Needlewood.ID)) return Needlewood.wild(world,p,context.random());
        if (id.equals(DreamPollen.ID)) return Grove.grow(world,p,id,context.random().nextInt(3));
        if (id.equals(Chimepipe.ID)) return Chimepipe.grow(world,p,context.random());
        if (id.equals(DawnMist.ID)) return DawnMist.bank(world,p,context.random());
        if (id.equals(Clearspace.ID)) return Clearspace.wild(world,p,context.random());
        if (id.equals(ThawTree.ID)) return ThawTree.grow(world,p,context.random());
        if (id.equals("rain_canopy_tree")) {
            if (!below.is(BlockTags.DIRT) || !tree(world,p,true)) return false;
            // One candidate per natural canopy, deterministic so the tree feature keeps its old random sequence.
            long seed=net.minecraft.util.Mth.getSeed(p);
            if (Math.floorMod(seed,3)==0)
                world.scheduleTick(p.above(2),block("rain_canopy_trunk"),30+Math.floorMod(seed>>8,60));
            return true;
        }
        if (id.equals(Geocarp.ID)) return Geocarp.wild(world,p);
        if (id.equals("floating_trileaf")) return Trileaf.release(world,p.above(4+context.random().nextInt(12)));
        if (id.equals(VaporTree.FRUIT)) return VaporTree.wild(world,p);
        if (id.equals(TramVine.ID)) return TramVine.wild(world,p.below());
        if (id.equals(ReefStratum.BED)) return world.getBiome(p).is(ReefStratum.ABYSS)
                && ReefStratum.settle(world,p,Direction.from2DDataValue(context.random().nextInt(4)));
        if (id.equals(RiftFossil.COLONY)) return RiftFossil.settle(world,p,Direction.from2DDataValue(context.random().nextInt(4)));
        if (id.equals(RiftFossil.ID)) return RiftFossil.attach(world,p);
        if (id.equals("white_tower_coral")) {
            if (p.getY()>world.getSeaLevel()-18 || !world.isWaterAt(p)) return false;
            boolean placed=false;
            for (var q : BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1))) {
                var bed=world.getBlockState(q.below());
                if (!Tower.soft(bed)) continue;
                if (world.getBlockState(q).is(Blocks.WATER) && context.random().nextBoolean())
                    placed|=world.setBlock(q,block(id).defaultBlockState(),2);
            }
            return placed;
        }
        if (id.equals(FissureMoss.WILD) || id.equals(FissureMoss.CAVE))
            return FissureMoss.patch(world,p,context.random(),id.equals(FissureMoss.CAVE));
        if (id.equals("resin_grass")) {
            if (!world.getBlockState(p).is(Blocks.WATER) || !world.isWaterAt(p.above())) return false;
        } else if (!world.isEmptyBlock(p)) return false;
        if (id.equals(DishBloom.ID)) {
            var flower=DishBloom.planted(world,p);
            if (flower==null || !DishBloom.spaced(world,p) || !world.setBlock(p,flower,2)) return false;
            world.scheduleTick(p,flower.getBlock(),DishBloom.INTERVAL);
            return true;
        }
        var state=block(id).defaultBlockState();
        return state.canSurvive(world,p) && world.setBlock(p,state,2);
    }

    static final class Canopy extends TreePart {
        private final String kind;
        Canopy(String kind) {
            super(Properties.ofFullCopy(kind.equals("foliage")?Blocks.OAK_LEAVES:Blocks.OAK_PLANKS).noOcclusion().randomTicks());
            this.kind=kind;
            registerDefaultState(defaultBlockState().setValue(Grove.MATURE,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,Grove.MATURE); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return switch(kind) {
                case "pool" -> box(0,0,0,16,4,16);
                case "hub" -> Shapes.block();
                case "root","trunk" -> Shapes.block();
                case "rim","corner" -> Shapes.block();
                case "branch" -> box(0,3,0,16,16,16);
                default -> box(0,0,0,16,12,16);
            };
        }
        @Override protected FluidState getFluidState(BlockState s) {
            return kind.equals("pool")?Fluids.WATER.getSource(false):super.getFluidState(s);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            if (kind.equals("trunk") && DayNightEcology.colonize(w)) DuskFirefly.colonize(w,p);
        }
        @Override protected void randomTick(BlockState s,ServerLevel world,BlockPos p,RandomSource random) {
            if (kind.equals("root") && world.isEmptyBlock(p.above()) && world.getBlockState(p.below()).is(BlockTags.DIRT))
                tree(world,p,false);
        }
        boolean harvestable() { return kind.equals("pool"); }
        BlockPos center(Level w,BlockPos p) {
            boolean complete=true;
            for (var q:BlockPos.betweenClosed(p.offset(-1,-1,-1),p.offset(1,-1,1))) {
                if (!w.hasChunkAt(q)) complete=false;
                else if (w.getBlockState(q).is(block("rain_canopy_hub"))) return q.above();
            }
            return complete?p:null;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (!harvestable() || !player.getMainHandItem().isEmpty() || !player.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(p)))
                return InteractionResult.PASS;
            if (w instanceof ServerLevel world) {
                // 同一朵花共用中心的采蜜间隔
                var center=center(w,p);
                if (center==null || !w.getBlockState(center).is(this) || HarvestTempo.waiting(world,center,this,player,
                        "message.miststar.harvest.plant.nectar")) return InteractionResult.CONSUME;
                popResource(w,p,new ItemStack(Wildlife.get("rain_canopy_nectar")));
                HarvestTempo.start(world,center,HarvestTempo.Cycle.SOFT);
                Wildlife.award((ServerPlayer)player,"canopy_pool");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    static final class Bloom extends BushBlock {
        // 前七种颜色保持原有模型序号，花色同时决定移植、提示和制出的染料
        private static final Item[] DYES={Items.BLUE_DYE,Items.RED_DYE,Items.ORANGE_DYE,Items.YELLOW_DYE,
                Items.GREEN_DYE,Items.CYAN_DYE,Items.PURPLE_DYE,Items.WHITE_DYE,Items.LIGHT_GRAY_DYE,
                Items.GRAY_DYE,Items.BLACK_DYE,Items.BROWN_DYE,Items.LIME_DYE,Items.LIGHT_BLUE_DYE,
                Items.MAGENTA_DYE,Items.PINK_DYE};
        static final int COLORS=DYES.length;
        static final IntegerProperty TONE=IntegerProperty.create("tone",0,COLORS-1);
        static final class FlowerItem extends BlockItem {
            FlowerItem(Block block) { super(block,new Item.Properties()); }
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,
                    List<net.minecraft.network.chat.Component> lines,TooltipFlag flag) {
                super.appendHoverText(stack,context,lines,flag);
                lines.add(net.minecraft.network.chat.Component.translatable(dye(stack).getDescriptionId())
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        Bloom() { super(Properties.ofFullCopy(Blocks.POPPY).offsetType(OffsetType.NONE)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(TONE); }
        private static int tone(ItemStack stack) {
            var data=stack.get(DataComponents.CUSTOM_MODEL_DATA);
            return data==null?0:Math.clamp(data.value(),0,COLORS-1);
        }
        static Item dye(ItemStack stack) { return DYES[tone(stack)]; }
        static ItemStack flower(int tone) {
            var stack=new ItemStack(block("cloud_bloom_flower"));
            if (tone!=0) stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(tone));
            return stack;
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(TONE,tone(ctx.getItemInHand()));
        }
        @Override public ItemStack getCloneItemStack(BlockState state,net.minecraft.world.phys.HitResult target,
                LevelReader level,BlockPos pos,Player player) {
            return flower(state.getValue(TONE));
        }
        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            for (var stack:drops) if (stack.is(asItem()) && state.getValue(TONE)!=0)
                stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(state.getValue(TONE)));
            return drops;
        }
        @Override protected com.mojang.serialization.MapCodec<Bloom> codec() { return com.mojang.serialization.MapCodec.unit(this); }
    }

    static class Tower extends SeagrassBlock {
        static final String FRAGMENT="white_tower_coral_fragment";
        private static final VoxelShape TOWER=box(2,0,2,14,16,14);
        static boolean soft(BlockState bed) {
            return bed.is(BlockTags.SAND) || bed.is(BlockTags.DIRT) || bed.is(Blocks.GRAVEL) || bed.is(Blocks.CLAY);
        }
        Tower() { super(Properties.ofFullCopy(Blocks.SEAGRASS).offsetType(OffsetType.NONE).strength(.6f).sound(SoundType.CORAL_BLOCK)); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return TOWER; }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return false; }
    }

    static final class BrokenTower extends Tower {
        private static final VoxelShape SHAPE=box(2,0,3.5,13.75,4.5,12);
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return SHAPE; }
        @Override protected boolean mayPlaceOn(BlockState bed,BlockGetter world,BlockPos p) {
            return soft(bed) && super.mayPlaceOn(bed,world,p);
        }
        @Override protected void onPlace(BlockState state,Level world,BlockPos p,BlockState old,boolean moved) {
            super.onPlace(state,world,p,old,moved);
            if (!world.isClientSide && !old.is(this)) world.scheduleTick(p,this,200);
        }
        @Override public void setPlacedBy(Level world,BlockPos p,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
            if (placer instanceof ServerPlayer player) Wildlife.award(player,"return_tower");
        }
        @Override protected void tick(BlockState state,ServerLevel world,BlockPos p,RandomSource random) {
            if (state.canSurvive(world,p)) world.setBlockAndUpdate(p,block("white_tower_coral").defaultBlockState());
        }
    }

    static final class BroodShell extends Block {
        static final String ID="thunder_shock_cracked_brood_shell";
        private static final VoxelShape SHAPE=box(3,0,3,13,9.5,13);
        BroodShell() {
            super(Properties.of().noOcclusion().noCollission().strength(.1f).sound(SoundType.BONE_BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACE); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACE,context.getHorizontalDirection().getOpposite());
        }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext c) { return SHAPE; }
        @Override protected boolean canSurvive(BlockState state,LevelReader w,BlockPos p) {
            return Block.canSupportCenter(w,p.below(),Direction.UP);
        }
        @Override protected BlockState updateShape(BlockState state,Direction dir,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos other) {
            return dir==Direction.DOWN && !state.canSurvive(w,p)?Blocks.AIR.defaultBlockState():state;
        }
    }

    static final String HUSK="vapor_cloud_fruit_spent_husk";

    static final class Husk extends Block {
        private static final VoxelShape SHAPE=box(3,0,3,13,10,14);
        Husk() { super(Properties.ofFullCopy(Blocks.MELON).noOcclusion().strength(.3f)); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return SHAPE; }
    }

    static final class Fruit extends Block {
        Fruit() { super(Properties.ofFullCopy(Blocks.MELON).noOcclusion().randomTicks()); }
        private void spray(ServerLevel w,BlockPos p) {
            if (w.getBlockTicks().hasScheduledTick(p,this)) return;
            w.scheduleTick(p,this,30);
            puff(w,p);
        }
        private void puff(ServerLevel w,BlockPos p) {
            var smoke=new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.42f,.24f,.14f),1.4f);
            for (int i=0;i<5;i++) w.sendParticles(smoke,p.getX()+.5,p.getY()+.65+i*.21,p.getZ()+.5,6,.05+i*.04,.09,.05+i*.04,0);
        }
        @Override public void stepOn(Level level,BlockPos p,BlockState s,net.minecraft.world.entity.Entity entity) {
            if (level instanceof ServerLevel w) spray(w,p);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos p,Player player,BlockHitResult hit) {
            if (level instanceof ServerLevel w) {
                spray(w,p);
                Wildlife.award(player,"fruit_fog");
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            if (LocalWeather.wet(w,p.above())) spray(w,p);
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
            puff(w,p);
            w.setBlockAndUpdate(p,block(HUSK).defaultBlockState());
        }
    }

    static final class Indigo extends BushBlock {
        @Override protected com.mojang.serialization.MapCodec<Indigo> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        Indigo() { super(Properties.ofFullCopy(Blocks.FERN).randomTicks().offsetType(OffsetType.NONE)); }
        @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) {
            return s.is(block("indigo_mat_soil")) || super.mayPlaceOn(s,w,p);
        }
        @Override protected void randomTick(BlockState s,ServerLevel world,BlockPos p,RandomSource random) {
            var soil=world.getBlockState(p.below());
            if (random.nextInt(40)==0 && (soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK)))
                world.setBlockAndUpdate(p.below(),block("indigo_mat_soil").defaultBlockState());
        }
    }

    static final class Resin extends SeagrassBlock {
        Resin() { super(Properties.ofFullCopy(Blocks.SEAGRASS).offsetType(OffsetType.NONE)); }

        @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
            super.setPlacedBy(w,p,s,placer,stack);
            if (w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.TOUGH);
        }

        @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
            if (!next.is(this) && w instanceof ServerLevel server) HarvestTempo.get(server).clear(p);
            super.onRemove(s,w,p,next,moving);
        }

        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return false; }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (!player.getMainHandItem().is(Items.SHEARS)) return InteractionResult.PASS;
            if (w instanceof ServerLevel world && !HarvestTempo.waiting(world,p,this,player,"message.miststar.harvest.plant.resin")) {
                HarvestTempo.start(world,p,HarvestTempo.Cycle.TOUGH);
                popResource(w,p,new ItemStack(Wildlife.get("resin_grass_resin")));
                player.getMainHandItem().hurtAndBreak(1,player,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                Wildlife.award((ServerPlayer)player,"milk_leaf");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    static final class Sprig extends Item {
        Sprig() { super(new Properties()); }
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
            var w=context.getLevel();
            var p=context.getClickedPos();
            var player=context.getPlayer();
            if (!w.getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD) && !w.getBlockState(p).is(Blocks.COBBLESTONE))
                return InteractionResult.PASS;
            if (player==null || !player.mayBuild() || !w.mayInteract(player,p)
                    || !player.mayUseItemAt(p,context.getClickedFace(),context.getItemInHand())) return InteractionResult.FAIL;
            if (!w.isClientSide && w.setBlockAndUpdate(p,block("stone_fissure_moss").defaultBlockState()))
                context.getItemInHand().consume(1,context.getPlayer());
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
